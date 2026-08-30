from app.agent import graph


def state(messages, kb_id=None, streaming=False):
    return {
        "messages": messages,
        "kb_id": kb_id,
        "context": [],
        "final_answer": "",
        "model": "",
        "streaming": streaming,
        "generation_messages": [],
    }


def test_last_user_message_uses_latest_user_turn():
    current = state(
        [
            {"role": "user", "content": "first"},
            {"role": "assistant", "content": "answer"},
            {"role": "user", "content": "latest"},
        ],
        kb_id=5,
    )

    assert graph._last_user_message(current) == "latest"
    assert graph.should_use_rag(current) is True


def test_greeting_branch_passes_full_history_to_one_llm_call(monkeypatch):
    captured = {"calls": 0}

    class FakeLLM:
        model_name = "fake-model"

        def chat(self, messages):
            captured["calls"] += 1
            captured["messages"] = messages
            return "hello back"

    monkeypatch.setattr(graph, "LLMClient", FakeLLM)
    current = state(
        [
            {"role": "user", "content": "earlier"},
            {"role": "assistant", "content": "earlier answer"},
            {"role": "user", "content": "你好"},
        ],
        kb_id=5,
    )

    final_state = graph.get_compiled_graph().invoke(current)

    assert final_state["context"] == []
    assert final_state["final_answer"] == "hello back"
    assert final_state["model"] == "fake-model"
    assert captured["calls"] == 1
    assert captured["messages"][1:] == current["messages"]


def test_rag_branch_retrieves_latest_question_and_passes_history_once(monkeypatch):
    captured = {"calls": 0}

    class FakeLLM:
        model_name = "fake-model"

        def chat(self, messages):
            captured["calls"] += 1
            captured["messages"] = messages
            return "grounded answer"

    def fake_retrieve(query, kb_id, top_k):
        captured["retrieve"] = (query, kb_id, top_k)
        return [{"content": "reference", "score": 0.9, "metadata": {}}]

    monkeypatch.setattr(graph, "LLMClient", FakeLLM)
    monkeypatch.setattr(graph, "retrieve", fake_retrieve)
    current = state(
        [
            {"role": "user", "content": "earlier"},
            {"role": "assistant", "content": "earlier answer"},
            {"role": "user", "content": "latest question"},
        ],
        kb_id=5,
    )

    final_state = graph.get_compiled_graph().invoke(current)

    assert captured["retrieve"] == ("latest question", 5, 5)
    assert final_state["context"][0]["content"] == "reference"
    assert final_state["model"] == "fake-model"
    assert captured["calls"] == 1
    assert captured["messages"][1:-1] == current["messages"][:-1]
    assert captured["messages"][-1]["content"].count("latest question") == 1


def test_streaming_graph_prepares_generation_messages_without_non_stream_call(monkeypatch):
    class FakeLLM:
        model_name = "fake-model"

        def chat(self, messages):
            raise AssertionError("streaming graph must not call non-stream chat")

    monkeypatch.setattr(graph, "LLMClient", FakeLLM)
    current = state(
        [
            {"role": "user", "content": "earlier"},
            {"role": "assistant", "content": "earlier answer"},
            {"role": "user", "content": "latest"},
        ],
        streaming=True,
    )

    final_state = graph.get_compiled_graph().invoke(current)

    assert final_state["final_answer"] == ""
    assert final_state["model"] == "fake-model"
    assert final_state["generation_messages"][1:] == current["messages"]


def test_streaming_graph_rag_branch_retrieves_and_prepares_grounded_messages(monkeypatch):
    captured = {}

    class FakeLLM:
        model_name = "fake-model"

        def chat(self, messages):
            raise AssertionError("streaming graph must not call non-stream chat")

    def fake_retrieve(query, kb_id, top_k):
        captured["retrieve"] = (query, kb_id, top_k)
        return [{"content": "reference", "score": 0.9, "metadata": {}}]

    monkeypatch.setattr(graph, "LLMClient", FakeLLM)
    monkeypatch.setattr(graph, "retrieve", fake_retrieve)
    current = state(
        [
            {"role": "user", "content": "earlier"},
            {"role": "assistant", "content": "earlier answer"},
            {"role": "user", "content": "latest question"},
        ],
        kb_id=5,
        streaming=True,
    )

    final_state = graph.get_compiled_graph().invoke(current)

    assert captured["retrieve"] == ("latest question", 5, 5)
    assert final_state["context"][0]["content"] == "reference"
    assert final_state["generation_messages"][1:-1] == current["messages"][:-1]
    assert final_state["generation_messages"][-1]["content"].count("latest question") == 1
