package org.example.aiknowledgebase.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.AgentChatRequest;
import org.example.aiknowledgebase.dto.AgentChatResponse;
import org.example.aiknowledgebase.dto.AgentMessage;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.http.MediaType;

import java.net.SocketTimeoutException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AiServiceClientTest {

    @Test
    void agentStreamReadsMetadataTokenAndDone() {
        RestTemplate restTemplate = new RestTemplate();
        ObjectMapper objectMapper = new ObjectMapper();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        AiServiceClient client = new AiServiceClient(
                restTemplate,
                objectMapper,
                "http://ai-service",
                new AiServiceExceptionTranslator(objectMapper)
        );
        AgentStreamListener listener = mock(AgentStreamListener.class);
        server.expect(requestTo("http://ai-service/agent/chat/stream"))
                .andRespond(withSuccess("""
                        data: {"type":"metadata","model":"fake-model","source":"llm","references":[]}

                        data: {"type":"token","token":"answer"}

                        data: [DONE]

                        """, MediaType.TEXT_EVENT_STREAM));

        client.agentChatStream(
                new AgentChatRequest(List.of(new AgentMessage("user", "question")), null),
                listener
        );

        verify(listener).onMetadata(new AgentStreamMetadata("fake-model", "llm", List.of()));
        verify(listener).onToken("answer");
        verify(listener).onDone();
        server.verify();
    }

    @Test
    void agentChatTranslatesReadTimeoutAtSharedPostBoundary() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        ObjectMapper objectMapper = new ObjectMapper();
        AiServiceClient client = new AiServiceClient(
                restTemplate,
                objectMapper,
                "http://ai-service",
                new AiServiceExceptionTranslator(objectMapper)
        );
        when(restTemplate.postForObject(
                eq("http://ai-service/agent/chat"),
                any(),
                eq(AgentChatResponse.class)
        )).thenThrow(new ResourceAccessException(
                "I/O error",
                new SocketTimeoutException("Read timed out")
        ));

        BusinessException thrown = assertThrows(
                BusinessException.class,
                () -> client.agentChat(new AgentChatRequest(
                        List.of(new AgentMessage("user", "question")),
                        null
                ))
        );

        assertEquals(504, thrown.getStatus().value());
    }

    @Test
    void agentStreamDoesNotExposeUpstreamErrorDetails() {
        RestTemplate restTemplate = new RestTemplate();
        ObjectMapper objectMapper = new ObjectMapper();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        AiServiceClient client = new AiServiceClient(
                restTemplate,
                objectMapper,
                "http://ai-service",
                new AiServiceExceptionTranslator(objectMapper)
        );
        AgentStreamListener listener = mock(AgentStreamListener.class);
        server.expect(requestTo("http://ai-service/agent/chat/stream"))
                .andRespond(withSuccess("""
                        data: {"type":"error","code":"AI_STREAM_ERROR","message":"secret at http://internal"}

                        """, MediaType.TEXT_EVENT_STREAM));

        BusinessException thrown = assertThrows(
                BusinessException.class,
                () -> client.agentChatStream(
                        new AgentChatRequest(List.of(new AgentMessage("user", "question")), null),
                        listener
                )
        );

        assertEquals("AI流式请求失败", thrown.getMessage());
        verify(listener, never()).onDone();
        server.verify();
    }

    @Test
    void agentStreamEarlyEofNeverSignalsDone() {
        RestTemplate restTemplate = new RestTemplate();
        ObjectMapper objectMapper = new ObjectMapper();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        AiServiceClient client = new AiServiceClient(
                restTemplate,
                objectMapper,
                "http://ai-service",
                new AiServiceExceptionTranslator(objectMapper)
        );
        AgentStreamListener listener = mock(AgentStreamListener.class);
        server.expect(requestTo("http://ai-service/agent/chat/stream"))
                .andRespond(withSuccess("""
                        data: {"type":"metadata","model":"fake-model","source":"llm","references":[]}

                        data: {"type":"token","token":"partial"}

                        """, MediaType.TEXT_EVENT_STREAM));

        BusinessException thrown = assertThrows(
                BusinessException.class,
                () -> client.agentChatStream(
                        new AgentChatRequest(List.of(new AgentMessage("user", "question")), null),
                        listener
                )
        );

        assertEquals("AI流式响应未完整结束", thrown.getMessage());
        verify(listener, never()).onDone();
        server.verify();
    }
}
