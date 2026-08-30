import sys
from pathlib import Path

import pytest


REPOSITORY_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPOSITORY_ROOT))

import scripts.reset_test_data as reset_test_data
from scripts.reset_test_data import (
    ApiClient,
    build_message_rows,
    build_seed_plan,
    prepare_java_artifact,
    require_reset_confirmation,
    validate_reset_volumes,
    wait_for_java,
)


def test_seed_plan_contains_exactly_one_hundred_rows() -> None:
    plan = build_seed_plan()

    assert plan.table_counts == {
        "user": 2,
        "knowledge_base": 4,
        "document": 4,
        "conversation": 10,
        "message": 80,
    }
    assert sum(plan.table_counts.values()) == 100
    assert len(plan.users) == 2
    assert all(user.knowledge_base_count == 2 for user in plan.users)
    assert all(user.document_count == 2 for user in plan.users)
    assert all(user.conversation_count == 5 for user in plan.users)
    assert all(user.message_count == 40 for user in plan.users)
    assert plan.seeded_message_count == 78
    assert plan.live_chat_message_count == 2


def test_reset_volume_validation_accepts_only_business_data_volumes() -> None:
    volumes = [
        "stage3-api-debugging_mysql_data",
        "stage3-api-debugging_shared_uploads",
        "stage3-api-debugging_chroma_data",
        "ai-knowledge-base_mysql_data",
        "ai-knowledge-base_shared_uploads",
        "ai-knowledge-base_chroma_data",
    ]

    assert validate_reset_volumes(volumes) == volumes


@pytest.mark.parametrize(
    "volume",
    [
        "stage3-api-debugging_huggingface_cache",
        "mysql_data",
        "unrelated_project_mysql_data",
        "",
    ],
)
def test_reset_volume_validation_rejects_cache_and_unscoped_volumes(volume: str) -> None:
    with pytest.raises(ValueError, match="refusing to reset volume"):
        validate_reset_volumes([volume])


def test_message_rows_leave_one_exchange_for_the_live_chat() -> None:
    conversation_ids = list(range(101, 111))

    rows = build_message_rows(conversation_ids)

    assert len(rows) == 78
    for conversation_id in conversation_ids[:-1]:
        conversation_rows = [row for row in rows if row.conversation_id == conversation_id]
        assert [row.role for row in conversation_rows] == ["user", "assistant"] * 4
    final_rows = [row for row in rows if row.conversation_id == conversation_ids[-1]]
    assert [row.role for row in final_rows] == ["user", "assistant"] * 3
    assert all("test data" in row.content for row in rows)


def test_message_rows_require_exactly_ten_conversations() -> None:
    with pytest.raises(ValueError, match="exactly 10"):
        build_message_rows([1, 2])


def test_destructive_reset_requires_explicit_confirmation() -> None:
    with pytest.raises(ValueError, match="--confirm-reset"):
        require_reset_confirmation(False)

    require_reset_confirmation(True)


def test_java_image_build_packages_the_jar_first(tmp_path) -> None:
    commands = []

    def fake_runner(command, **_kwargs):
        commands.append(command)
        target = tmp_path / "target"
        target.mkdir()
        (target / "app.jar").write_bytes(b"jar")
        return ""

    jar = prepare_java_artifact(tmp_path, fake_runner)

    assert commands == [[str(tmp_path / "mvnw.cmd"), "-DskipTests", "package"]]
    assert jar == tmp_path / "target" / "app.jar"


def test_java_image_build_fails_when_packaging_produces_no_jar(tmp_path) -> None:
    with pytest.raises(RuntimeError, match="did not produce"):
        prepare_java_artifact(tmp_path, lambda *_args, **_kwargs: "")


def test_local_api_client_ignores_host_proxy_settings() -> None:
    api = ApiClient("http://127.0.0.1:8080")
    try:
        assert api.client._trust_env is False
    finally:
        api.close()


def test_health_polling_ignores_host_proxy_settings(monkeypatch) -> None:
    captured = {}

    class FakeResponse:
        status_code = 200

        @staticmethod
        def json():
            return {"code": 200}

    class FakeClient:
        def __init__(self, **kwargs):
            captured.update(kwargs)

        def __enter__(self):
            return self

        def __exit__(self, *_args):
            return None

        @staticmethod
        def get(*_args, **_kwargs):
            return FakeResponse()

    monkeypatch.setattr(reset_test_data.httpx, "Client", FakeClient)

    wait_for_java("http://127.0.0.1:8080", timeout_seconds=1)

    assert captured["trust_env"] is False
