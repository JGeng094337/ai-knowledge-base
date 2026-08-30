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
    void parsesMetadataTokenAndDone() {
        var metadata = protocol.accept("""
                {"type":"metadata","model":"fake-model","source":"rag","references":[{"content":"ref"}]}
                """);
        var token = protocol.accept("{\"type\":\"token\",\"token\":\"partial\"}");
        var done = protocol.accept("[DONE]");

        assertEquals(AiStreamProtocol.EventKind.METADATA, metadata.kind());
        assertEquals("fake-model", metadata.metadata().model());
        assertEquals("rag", metadata.metadata().source());
        assertEquals("ref", metadata.metadata().references().getFirst().get("content"));
        assertEquals(AiStreamProtocol.EventKind.TOKEN, token.kind());
        assertEquals("partial", token.token());
        assertEquals(AiStreamProtocol.EventKind.DONE, done.kind());
        assertDoesNotThrow(protocol::finishOnEof);
    }

    @Test
    void errorJsonIsNotOrdinaryData() {
        var error = protocol.accept(
                "{\"type\":\"error\",\"code\":\"AI_STREAM_ERROR\",\"message\":\"stream failed\"}"
        );

        assertEquals(AiStreamProtocol.EventKind.ERROR, error.kind());
        assertEquals("stream failed", error.errorMessage());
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
    void unknownFrameIsProtocolFailure() {
        BusinessException thrown = assertThrows(
                BusinessException.class,
                () -> protocol.accept("{\"unexpected\":true}")
        );

        assertEquals(502, thrown.getStatus().value());
        assertEquals("AI流式响应格式错误", thrown.getMessage());
    }

    @Test
    void tokenBeforeMetadataIsProtocolFailure() {
        BusinessException thrown = assertThrows(
                BusinessException.class,
                () -> protocol.accept("{\"type\":\"token\",\"token\":\"partial\"}")
        );

        assertEquals("AI流式响应格式错误", thrown.getMessage());
    }

    @Test
    void doneBeforeMetadataIsProtocolFailure() {
        BusinessException thrown = assertThrows(
                BusinessException.class,
                () -> protocol.accept("[DONE]")
        );

        assertEquals("AI流式响应格式错误", thrown.getMessage());
    }

    @Test
    void duplicateMetadataIsProtocolFailure() {
        String metadata = "{\"type\":\"metadata\",\"model\":\"fake-model\",\"source\":\"llm\",\"references\":[]}";
        protocol.accept(metadata);

        BusinessException thrown = assertThrows(
                BusinessException.class,
                () -> protocol.accept(metadata)
        );

        assertEquals("AI流式响应格式错误", thrown.getMessage());
    }

    @Test
    void doneRequiresAtLeastOneNonEmptyToken() {
        protocol.accept("{\"type\":\"metadata\",\"model\":\"fake-model\",\"source\":\"llm\",\"references\":[]}");
        protocol.accept("{\"type\":\"token\",\"token\":\"\"}");

        BusinessException thrown = assertThrows(
                BusinessException.class,
                () -> protocol.accept("[DONE]")
        );

        assertEquals("AI流式响应格式错误", thrown.getMessage());
    }
}
