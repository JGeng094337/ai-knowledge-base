package org.example.aiknowledgebase.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.AgentChatRequest;
import org.example.aiknowledgebase.dto.AgentChatResponse;
import org.example.aiknowledgebase.dto.AgentMessage;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.SocketTimeoutException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiServiceClientTest {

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
}
