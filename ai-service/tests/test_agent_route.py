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
