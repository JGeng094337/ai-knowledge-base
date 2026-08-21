package org.example.aiknowledgebase.dto;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.http.MockHttpInputMessage;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DocumentProcessResponseMappingTest {

    @Test
    void mapsPythonSnakeCaseResponseToJavaRecord() throws Exception {
        String pythonJson = """
                {
                  "document_id": 12,
                  "kb_id": 999001,
                  "chunk_count": 2,
                  "status": "completed"
                }
                """;

        MockHttpInputMessage input = new MockHttpInputMessage(
                pythonJson.getBytes(StandardCharsets.UTF_8)
        );
        input.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        MappingJackson2HttpMessageConverter converter =
                new MappingJackson2HttpMessageConverter();

        DocumentProcessResponse response =
                (DocumentProcessResponse) converter.read(
                        DocumentProcessResponse.class,
                        input
        );

        assertEquals(12L, response.documentId());
        assertEquals(999001, response.kbId());
        assertEquals(2, response.chunkCount());
        assertEquals("completed", response.status());
    }
}
