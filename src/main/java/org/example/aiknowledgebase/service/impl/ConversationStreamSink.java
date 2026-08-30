package org.example.aiknowledgebase.service.impl;

import org.example.aiknowledgebase.client.AgentStreamMetadata;
import org.example.aiknowledgebase.dto.ConversationStreamCompletedEvent;

/** Conversation流式业务向客户端输出事件的最小边界。 */
public interface ConversationStreamSink {

    void metadata(AgentStreamMetadata metadata);

    void token(String token);

    void completed(ConversationStreamCompletedEvent event);

    void error(String message);

    void done();

    void complete();
}
