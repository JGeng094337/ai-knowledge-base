package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.client.AiServiceClient;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.DocumentProcessResponse;
import org.example.aiknowledgebase.entity.Document;
import org.example.aiknowledgebase.service.impl.DocumentLifecycleServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class DocumentLifecycleServiceImplTest {
    private final DocumentService documentService = mock(DocumentService.class);
    private final AiServiceClient aiServiceClient = mock(AiServiceClient.class);
    private final DocumentLifecycleServiceImpl lifecycle =
            new DocumentLifecycleServiceImpl(documentService, aiServiceClient);

    @Test
    void completesClaimedDocumentWithTrustedChunkCount() {
        Document document = document(12L, 4L);
        DocumentProcessResponse response = new DocumentProcessResponse(12L, 4, 3, "completed");
        when(documentService.claimForProcessing(12L, 4L, 7L)).thenReturn(document);
        when(aiServiceClient.processDocument(document)).thenReturn(response);

        DocumentProcessResponse actual = lifecycle.processDocument(12L, 4L, 7L);

        assertSame(response, actual);
        verify(documentService).completeProcessing(12L, 3);
    }

    @Test
    void pythonFailureMarksDocumentFailedAndRethrowsSamePrimaryException() {
        Document document = document(12L, 4L);
        RuntimeException primary = new RuntimeException("python unavailable");
        when(documentService.claimForProcessing(12L, 4L, 7L)).thenReturn(document);
        when(aiServiceClient.processDocument(document)).thenThrow(primary);

        RuntimeException thrown = assertThrows(
                RuntimeException.class,
                () -> lifecycle.processDocument(12L, 4L, 7L)
        );

        assertSame(primary, thrown);
        verify(documentService).failProcessing(12L);
    }

    @Test
    void failureStateWriteFailureIsLoggedWithoutReplacingPrimary(CapturedOutput output) {
        Document document = document(12L, 4L);
        RuntimeException primary = new RuntimeException("python unavailable");
        RuntimeException secondary = new RuntimeException("mysql update failed");
        when(documentService.claimForProcessing(12L, 4L, 7L)).thenReturn(document);
        when(aiServiceClient.processDocument(document)).thenThrow(primary);
        org.mockito.Mockito.doThrow(secondary).when(documentService).failProcessing(12L);

        RuntimeException thrown = assertThrows(
                RuntimeException.class,
                () -> lifecycle.processDocument(12L, 4L, 7L)
        );

        assertSame(primary, thrown);
        assertTrue(output.getOut().contains("文档处理失败状态回写异常，文档ID=12"));
        assertTrue(output.getOut().contains("mysql update failed"));
    }

    @ParameterizedTest
    @MethodSource("invalidResponses")
    void mismatchedPythonResponseMarksFailedAndReturnsBadGateway(DocumentProcessResponse invalidResponse) {
        Document document = document(12L, 4L);
        when(documentService.claimForProcessing(12L, 4L, 7L)).thenReturn(document);
        when(aiServiceClient.processDocument(document)).thenReturn(invalidResponse);

        BusinessException thrown = assertThrows(
                BusinessException.class,
                () -> lifecycle.processDocument(12L, 4L, 7L)
        );

        assertEquals(502, thrown.getStatus().value());
        verify(documentService).failProcessing(12L);
    }

    static java.util.stream.Stream<DocumentProcessResponse> invalidResponses() {
        return java.util.stream.Stream.of(
                new DocumentProcessResponse(99L, 4, 3, "completed"),
                new DocumentProcessResponse(12L, 99, 3, "completed"),
                new DocumentProcessResponse(12L, 4, 0, "completed"),
                new DocumentProcessResponse(12L, 4, 3, "failed")
        );
    }

    private Document document(Long documentId, Long kbId) {
        Document document = new Document();
        document.setId(documentId);
        document.setKbId(kbId);
        document.setFilePath("D:\\trusted\\stored.txt");
        document.setOriginalName("stored.txt");
        return document;
    }
}
