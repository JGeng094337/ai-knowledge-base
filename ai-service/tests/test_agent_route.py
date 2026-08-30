from fastapi.testclient import TestClient

from app import main
from app.agent import router as agent_router


client = TestClient(main.app, raise_server_exceptions=False)


def test_agent_chat_invokes_compiled_graph(monkeypatch):
    captured = {}

    class FakeGraph:
        def invoke(self, state):
            captured.update(state)
            return {
                **state,
                "context": [],
                "final_answer": "answer",
                "model": "fake-model",
            }

    monkeypatch.setattr(agent_router, "get_compiled_graph", lambda: FakeGraph())
    response = client.post(
        "/agent/chat",
        json={
            "messages": [{"role": "user", "content": "你好"}],
            "kb_id": None,
        },
    )

    assert response.status_code == 200
    assert response.json()["answer"] == "answer"
    assert response.json()["source"] == "llm"
    assert captured["messages"][-1]["content"] == "你好"


def test_agent_chat_rejects_empty_history():
    response = client.post("/agent/chat", json={"messages": [], "kb_id": None})

    assert response.status_code == 422


def test_agent_stream_uses_compiled_graph_with_full_history(monkeypatch):
    captured = {}

    class FakeGraph:
        def invoke(self, state):
            captured.update(state)
            return {
                **state,
                "context": [{"content": "reference", "score": 0.9, "metadata": {}}],
                "generation_messages": state["messages"],
                "model": "fake-model",
            }

    class FakeLLM:
        model_name = "fake-model"

        def chat_stream(self, messages):
            assert messages[-1]["content"] == "latest"
            yield "first"
            yield " second"

    monkeypatch.setattr(agent_router, "get_compiled_graph", lambda: FakeGraph())
    monkeypatch.setattr(agent_router, "LLMClient", FakeLLM)

    response = client.post(
        "/agent/chat/stream",
        json={
            "messages": [
                {"role": "user", "content": "earlier"},
                {"role": "assistant", "content": "earlier answer"},
                {"role": "user", "content": "latest"},
            ],
            "kb_id": 4,
        },
    )

    assert response.status_code == 200
    assert '"type": "metadata"' in response.text
    assert '"model": "fake-model"' in response.text
    assert '"type": "token"' in response.text
    assert "first" in response.text
    assert "[DONE]" in response.text
    assert captured["messages"][-1]["content"] == "latest"
    assert captured["kb_id"] == 4
    assert captured["streaming"] is True


def test_agent_stream_error_does_not_expose_internal_exception_or_done(monkeypatch):
    class FakeGraph:
        def invoke(self, state):
            return {
                **state,
                "context": [],
                "generation_messages": state["messages"],
                "model": "fake-model",
            }

    def failing_stream(self, messages):
        raise RuntimeError("secret-stage3 https://internal.invalid")
        yield

    monkeypatch.setattr(agent_router, "get_compiled_graph", lambda: FakeGraph())
    monkeypatch.setattr(agent_router.LLMClient, "chat_stream", failing_stream)

    response = client.post(
        "/agent/chat/stream",
        json={"messages": [{"role": "user", "content": "hello"}], "kb_id": None},
    )

    assert response.status_code == 200
    assert "AI流式请求失败" in response.text
    assert "secret-stage3" not in response.text
    assert "internal.invalid" not in response.text
    assert "[DONE]" not in response.text
