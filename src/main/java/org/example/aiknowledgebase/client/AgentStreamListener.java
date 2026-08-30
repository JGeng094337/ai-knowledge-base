package org.example.aiknowledgebase.client;

/** 接收已校验的Python Agent SSE事件；业务落库由调用者决定。 */
public interface AgentStreamListener {

    void onMetadata(AgentStreamMetadata metadata);

    void onToken(String token);

    void onDone();
}
