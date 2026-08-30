"""Rebuild and verify deterministic local test data through real APIs."""

from __future__ import annotations

import argparse
import base64
import json
import secrets
import subprocess
import tempfile
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Any

import httpx


REPOSITORY_ROOT = Path(__file__).resolve().parents[1]
COMPOSE_FILES = (
    REPOSITORY_ROOT / "docker-compose.yml",
    REPOSITORY_ROOT / "docker-compose.test-data.yml",
)
DEFAULT_PROJECT = "ai-knowledge-base"
LEGACY_PROJECT = "stage3-api-debugging"
TEST_PASSWORD = "Test@123456"


@dataclass(frozen=True)
class UserSeedPlan:
    username: str
    knowledge_base_count: int = 2
    document_count: int = 2
    conversation_count: int = 5
    message_count: int = 40


@dataclass(frozen=True)
class SeedPlan:
    users: tuple[UserSeedPlan, ...]
    table_counts: dict[str, int]
    seeded_message_count: int
    live_chat_message_count: int


@dataclass(frozen=True)
class MessageSeed:
    conversation_id: int
    role: str
    content: str


def build_seed_plan() -> SeedPlan:
    users = (UserSeedPlan("test-1"), UserSeedPlan("test-2"))
    return SeedPlan(
        users=users,
        table_counts={
            "user": 2,
            "knowledge_base": 4,
            "document": 4,
            "conversation": 10,
            "message": 80,
        },
        seeded_message_count=78,
        live_chat_message_count=2,
    )


def validate_reset_volumes(volumes: list[str]) -> list[str]:
    allowed_projects = ("stage3-api-debugging", "ai-knowledge-base")
    allowed_suffixes = ("mysql_data", "shared_uploads", "chroma_data")
    allowed = {
        f"{project}_{suffix}"
        for project in allowed_projects
        for suffix in allowed_suffixes
    }
    for volume in volumes:
        if volume not in allowed:
            raise ValueError(f"refusing to reset volume: {volume!r}")
    return volumes


def build_message_rows(conversation_ids: list[int]) -> list[MessageSeed]:
    if len(conversation_ids) != 10:
        raise ValueError("message seed requires exactly 10 conversations")

    rows: list[MessageSeed] = []
    for conversation_index, conversation_id in enumerate(conversation_ids, start=1):
        exchange_count = 3 if conversation_index == 10 else 4
        for exchange_index in range(1, exchange_count + 1):
            rows.append(
                MessageSeed(
                    conversation_id,
                    "user",
                    f"test data conversation {conversation_index} question {exchange_index}",
                )
            )
            rows.append(
                MessageSeed(
                    conversation_id,
                    "assistant",
                    f"test data conversation {conversation_index} answer {exchange_index}",
                )
            )
    return rows


def require_reset_confirmation(confirm_reset: bool) -> None:
    if not confirm_reset:
        raise ValueError("destructive reset requires --confirm-reset")


def prepare_java_artifact(repository_root: Path, command_runner) -> Path:
    command_runner(
        [str(repository_root / "mvnw.cmd"), "-DskipTests", "package"]
    )
    jars = sorted((repository_root / "target").glob("*.jar"))
    if not jars:
        raise RuntimeError("Maven package did not produce target/*.jar")
    return jars[0]


def parse_dotenv(path: Path) -> dict[str, str]:
    if not path.exists():
        return {}
    values: dict[str, str] = {}
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip()
    return values


def ensure_root_env() -> Path:
    env_path = REPOSITORY_ROOT / ".env"
    values = parse_dotenv(env_path)
    ai_values = parse_dotenv(REPOSITORY_ROOT / "ai-service" / ".env")

    values.setdefault("MYSQL_ROOT_PASSWORD", secrets.token_urlsafe(24))
    values.setdefault("MYSQL_HOST_PORT", "3307")
    values.setdefault(
        "JWT_SECRET",
        base64.b64encode(secrets.token_bytes(32)).decode("ascii"),
    )
    values.setdefault("JWT_EXPIRATION_MS", "86400000")
    values.setdefault("AI_SERVICE_CONNECT_TIMEOUT_MS", "3000")
    values.setdefault("AI_SERVICE_READ_TIMEOUT_MS", "120000")
    for key in ("DEEPSEEK_API_KEY", "DEEPSEEK_BASE_URL", "LLM_MODEL"):
        if key not in values and ai_values.get(key):
            values[key] = ai_values[key]
    values.setdefault("DEEPSEEK_API_KEY", "")
    values.setdefault("DEEPSEEK_BASE_URL", "https://api.deepseek.com")
    values.setdefault("LLM_MODEL", "deepseek-v4-flash")

    ordered_keys = (
        "MYSQL_ROOT_PASSWORD",
        "MYSQL_HOST_PORT",
        "JWT_SECRET",
        "JWT_EXPIRATION_MS",
        "AI_SERVICE_CONNECT_TIMEOUT_MS",
        "AI_SERVICE_READ_TIMEOUT_MS",
        "DEEPSEEK_API_KEY",
        "DEEPSEEK_BASE_URL",
        "LLM_MODEL",
    )
    env_path.write_text(
        "\n".join(f"{key}={values[key]}" for key in ordered_keys) + "\n",
        encoding="utf-8",
    )
    return env_path


def run(command: list[str], *, input_text: str | None = None) -> str:
    completed = subprocess.run(
        command,
        cwd=REPOSITORY_ROOT,
        input=input_text,
        text=True,
        encoding="utf-8",
        errors="replace",
        capture_output=True,
    )
    if completed.returncode != 0:
        output = "\n".join(part for part in (completed.stdout, completed.stderr) if part)
        raise RuntimeError(f"command failed ({completed.returncode}): {' '.join(command)}\n{output}")
    return completed.stdout.strip()


def compose_command(project: str, *arguments: str) -> list[str]:
    command = ["docker", "compose", "-p", project]
    for compose_file in COMPOSE_FILES:
        command.extend(("-f", str(compose_file)))
    command.extend(("--env-file", str(REPOSITORY_ROOT / ".env")))
    command.extend(arguments)
    return command


def existing_volumes() -> set[str]:
    output = run(["docker", "volume", "ls", "--format", "{{.Name}}"])
    return {line.strip() for line in output.splitlines() if line.strip()}


def reset_business_volumes(project: str) -> None:
    candidates = [
        f"{name}_{suffix}"
        for name in (LEGACY_PROJECT, project)
        for suffix in ("mysql_data", "shared_uploads", "chroma_data")
    ]
    targets = validate_reset_volumes(
        [volume for volume in candidates if volume in existing_volumes()]
    )
    for volume in targets:
        run(["docker", "volume", "rm", volume])


def wait_for_java(base_url: str, timeout_seconds: int = 240) -> None:
    deadline = time.monotonic() + timeout_seconds
    last_error = "not started"
    with httpx.Client(trust_env=False) as client:
        while time.monotonic() < deadline:
            try:
                response = client.get(f"{base_url}/api/ai/health", timeout=5)
                if response.status_code == 200 and response.json().get("code") == 200:
                    return
                last_error = f"HTTP {response.status_code}: {response.text[:200]}"
            except Exception as exception:  # startup polling deliberately retries connection errors
                last_error = str(exception)
            time.sleep(2)
    raise RuntimeError(f"Java/Python health did not become ready: {last_error}")


class ApiClient:
    def __init__(self, base_url: str):
        self.client = httpx.Client(base_url=base_url, timeout=180, trust_env=False)

    def close(self) -> None:
        self.client.close()

    def call(
        self,
        method: str,
        path: str,
        *,
        token: str | None = None,
        expected_status: int = 200,
        **kwargs: Any,
    ) -> Any:
        headers = dict(kwargs.pop("headers", {}))
        if token:
            headers["Authorization"] = f"Bearer {token}"
        response = self.client.request(method, path, headers=headers, **kwargs)
        if response.status_code != expected_status:
            raise RuntimeError(
                f"{method} {path} returned HTTP {response.status_code}: {response.text[:500]}"
            )
        payload = response.json()
        if payload.get("code") != expected_status:
            raise RuntimeError(f"{method} {path} returned business failure: {payload}")
        return payload.get("data")


def register_and_login(api: ApiClient, username: str) -> tuple[int, str]:
    email = f"{username}@example.com"
    api.call(
        "POST",
        "/api/auth/register",
        json={"username": username, "password": TEST_PASSWORD, "email": email},
    )
    login = api.call(
        "POST",
        "/api/auth/login",
        json={"username": username, "password": TEST_PASSWORD},
    )
    return int(login["user"]["id"]), str(login["token"])


def create_knowledge_bases(api: ApiClient, username: str, token: str) -> list[int]:
    ids: list[int] = []
    for index in range(1, 3):
        data = api.call(
            "POST",
            "/api/knowledge-bases",
            token=token,
            json={
                "name": f"{username} knowledge base {index}",
                "description": f"deterministic test data owned by {username}",
            },
        )
        ids.append(int(data["id"]))
    return ids


def upload_and_process_documents(
    api: ApiClient,
    username: str,
    token: str,
    knowledge_base_ids: list[int],
) -> list[int]:
    document_ids: list[int] = []
    for index, knowledge_base_id in enumerate(knowledge_base_ids, start=1):
        marker = f"{username.upper()}-KB-{index}-FACT"
        content = (
            f"This is deterministic test data for {username}.\n"
            f"The unique verification marker is {marker}.\n"
            "This document verifies upload, embedding, Chroma persistence, and RAG retrieval.\n"
        )
        uploaded = api.call(
            "POST",
            "/api/documents/upload",
            token=token,
            data={"kbId": str(knowledge_base_id)},
            files={"file": (f"{username}-kb-{index}.txt", content.encode("utf-8"), "text/plain")},
        )
        document_id = int(uploaded["id"])
        processed = api.call(
            "POST",
            "/api/ai/documents/process",
            token=token,
            json={"document_id": document_id, "kb_id": knowledge_base_id},
        )
        if processed["status"] != "completed" or int(processed["chunk_count"]) < 1:
            raise RuntimeError(f"document processing did not complete: {processed}")
        document_ids.append(document_id)
    return document_ids


def create_conversations(
    api: ApiClient,
    username: str,
    token: str,
    knowledge_base_ids: list[int],
) -> list[int]:
    ids: list[int] = []
    for index in range(1, 6):
        knowledge_base_id = knowledge_base_ids[(index - 1) % len(knowledge_base_ids)]
        data = api.call(
            "POST",
            "/api/conversations",
            token=token,
            json={"kbId": knowledge_base_id, "title": f"{username} test conversation {index}"},
        )
        ids.append(int(data["id"]))
    return ids


def mysql_sql(project: str, sql: str) -> str:
    return run(
        compose_command(
            project,
            "exec",
            "-T",
            "mysql",
            "sh",
            "-c",
            'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -D ai_knowledge_base',
        ),
        input_text=sql,
    )


def seed_messages(project: str, conversation_ids: list[int]) -> None:
    rows = build_message_rows(conversation_ids)
    values = ",\n".join(
        f"({row.conversation_id}, '{row.role}', '{row.content}', 0, CURRENT_TIMESTAMP)"
        for row in rows
    )
    mysql_sql(
        project,
        "INSERT INTO message "
        "(conversation_id, role, content, is_deleted, create_time) VALUES\n"
        f"{values};\n",
    )


def verify_database(project: str, expected_counts: dict[str, int]) -> None:
    union = " UNION ALL ".join(
        f"SELECT '{table}', COUNT(*) FROM `{table}`" for table in expected_counts
    )
    output = mysql_sql(project, union + ";\n")
    actual: dict[str, int] = {}
    for line in output.splitlines():
        table, count = line.split("\t", 1)
        actual[table] = int(count)
    if actual != expected_counts:
        raise RuntimeError(f"database counts mismatch: expected={expected_counts}, actual={actual}")

    grouped = mysql_sql(
        project,
        "SELECT conversation_id, COUNT(*) FROM message "
        "GROUP BY conversation_id ORDER BY conversation_id;\n",
    )
    per_conversation = [int(line.split("\t", 1)[1]) for line in grouped.splitlines()]
    if per_conversation != [8] * 10:
        raise RuntimeError(f"message distribution mismatch: {per_conversation}")


def verify_files_and_chroma(project: str, knowledge_base_ids: list[int]) -> None:
    file_count = int(
        run(
            compose_command(
                project,
                "exec",
                "-T",
                "java-app",
                "sh",
                "-c",
                "find /data/uploads -type f | wc -l",
            )
        )
    )
    if file_count != 4:
        raise RuntimeError(f"expected 4 uploaded files, found {file_count}")

    probe = (
        "import chromadb,json; "
        "c=chromadb.PersistentClient(path='/data/chroma'); "
        "print(json.dumps({x.name:c.get_collection(x.name).count() for x in c.list_collections()}))"
    )
    raw = run(
        compose_command(project, "exec", "-T", "ai-service", "python", "-c", probe)
    )
    collections = json.loads(raw.splitlines()[-1])
    expected_names = {f"kb_{knowledge_base_id}" for knowledge_base_id in knowledge_base_ids}
    if set(collections) != expected_names:
        raise RuntimeError(
            f"Chroma collections mismatch: expected={sorted(expected_names)}, actual={collections}"
        )
    if any(int(collections[name]) < 1 for name in expected_names):
        raise RuntimeError(f"one or more Chroma collections are empty: {collections}")


def verify_user_isolation(
    api: ApiClient,
    first_token: str,
    second_token: str,
    first_knowledge_base_id: int,
) -> None:
    first_page = api.call("GET", "/api/knowledge-bases?page=1&size=20", token=first_token)
    second_page = api.call("GET", "/api/knowledge-bases?page=1&size=20", token=second_token)
    if len(first_page["records"]) != 2 or len(second_page["records"]) != 2:
        raise RuntimeError("each test user must see exactly two knowledge bases")
    api.call(
        "GET",
        f"/api/knowledge-bases/{first_knowledge_base_id}",
        token=second_token,
        expected_status=404,
    )


def rebuild_test_data(project: str, base_url: str, build_images: bool) -> dict[str, Any]:
    require_reset_confirmation(True)
    plan = build_seed_plan()
    ensure_root_env()

    run(compose_command(project, "down", "--remove-orphans"))
    reset_business_volumes(project)
    up_arguments = ["up", "-d"]
    if build_images:
        prepare_java_artifact(REPOSITORY_ROOT, run)
        up_arguments.append("--build")
    run(compose_command(project, *up_arguments))
    wait_for_java(base_url)

    api = ApiClient(base_url)
    users: list[dict[str, Any]] = []
    all_knowledge_base_ids: list[int] = []
    all_conversation_ids: list[int] = []
    try:
        for user_plan in plan.users:
            user_id, token = register_and_login(api, user_plan.username)
            knowledge_base_ids = create_knowledge_bases(api, user_plan.username, token)
            document_ids = upload_and_process_documents(
                api,
                user_plan.username,
                token,
                knowledge_base_ids,
            )
            conversation_ids = create_conversations(
                api,
                user_plan.username,
                token,
                knowledge_base_ids,
            )
            users.append(
                {
                    "username": user_plan.username,
                    "user_id": user_id,
                    "token": token,
                    "knowledge_base_ids": knowledge_base_ids,
                    "document_ids": document_ids,
                    "conversation_ids": conversation_ids,
                }
            )
            all_knowledge_base_ids.extend(knowledge_base_ids)
            all_conversation_ids.extend(conversation_ids)

        seed_messages(project, all_conversation_ids)
        before_live_chat = int(mysql_sql(project, "SELECT COUNT(*) FROM message;\n"))
        if before_live_chat != plan.seeded_message_count:
            raise RuntimeError(f"expected 78 seeded messages, found {before_live_chat}")

        final_user = users[-1]
        final_conversation_id = final_user["conversation_ids"][-1]
        chat = api.call(
            "POST",
            f"/api/conversations/{final_conversation_id}/chat",
            token=final_user["token"],
            json={"message": "What is the unique verification marker in this knowledge base?"},
        )
        if not chat.get("assistantMessageId"):
            raise RuntimeError(f"live RAG chat did not persist an assistant message: {chat}")

        verify_database(project, plan.table_counts)
        verify_files_and_chroma(project, all_knowledge_base_ids)
        verify_user_isolation(
            api,
            users[0]["token"],
            users[1]["token"],
            users[0]["knowledge_base_ids"][0],
        )
    finally:
        api.close()

    return {
        "table_counts": plan.table_counts,
        "users": [
            {
                key: value
                for key, value in user.items()
                if key != "token"
            }
            for user in users
        ],
        "password": TEST_PASSWORD,
        "compose_project": project,
        "model_cache_volume": f"{LEGACY_PROJECT}_huggingface_cache",
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--confirm-reset",
        action="store_true",
        help="required acknowledgement that local MySQL, uploads, and Chroma data will be deleted",
    )
    parser.add_argument("--project", default=DEFAULT_PROJECT)
    parser.add_argument("--base-url", default="http://127.0.0.1:8080")
    parser.add_argument("--skip-build", action="store_true")
    parser.add_argument("--plan", action="store_true", help="print the 100-row plan without changing data")
    arguments = parser.parse_args()

    plan = build_seed_plan()
    if arguments.plan:
        print(json.dumps(plan.table_counts, ensure_ascii=False, indent=2))
        return 0

    require_reset_confirmation(arguments.confirm_reset)
    result = rebuild_test_data(arguments.project, arguments.base_url, not arguments.skip_build)
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
