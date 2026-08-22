package org.example.aiknowledgebase.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.aiknowledgebase.common.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AiStreamProtocolTest {

    private final AiStreamProtocol protocol = new AiStreamProtocol(new ObjectMapper());

    @Test
    void doneCompletesSuccessfully() {
        assertEquals(AiStreamProtocol.EventKind.DONE, protocol.accept("[DONE]"));

        assertDoesNotThrow(protocol::finishOnEof);
    }

    @Test
    void errorJsonIsNotOrdinaryData() {
        assertEquals(
                AiStreamProtocol.EventKind.ERROR,
                protocol.accept("{\"error\":true,\"message\":\"stream failed\"}")
        );
        assertEquals("stream failed", protocol.errorMessage());

        BusinessException thrown = assertThrows(BusinessException.class, protocol::finishOnEof);
        assertEquals(502, thrown.getStatus().value());
    }

    @Test
    void eofBeforeDoneThrowsProtocolFailure() {
        BusinessException thrown = assertThrows(BusinessException.class, protocol::finishOnEof);

        assertEquals(502, thrown.getStatus().value());
        assertEquals("AI流式响应未完整结束", thrown.getMessage());
    }

    @Test
    void partialTokenThenEofStillThrowsProtocolFailure() {
        assertEquals(
                AiStreamProtocol.EventKind.DATA,
                protocol.accept("{\"token\":\"partial\"}")
        );

        assertThrows(BusinessException.class, protocol::finishOnEof);
    }
}
