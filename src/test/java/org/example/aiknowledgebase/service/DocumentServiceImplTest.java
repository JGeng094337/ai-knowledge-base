package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.entity.Document;
import org.example.aiknowledgebase.mapper.DocumentMapper;
import org.example.aiknowledgebase.service.impl.DocumentServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentServiceImplTest {

    @TempDir
    Path uploadDir;

    @Test
    void removesStoredFileAndRetainsMapperFailureWhenInsertFails() throws Exception {
        DocumentMapper documentMapper = mock(DocumentMapper.class);
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        RuntimeException mapperFailure = new RuntimeException("mysql insert failed");
        when(documentMapper.insert(any(Document.class))).thenThrow(mapperFailure);
        DocumentServiceImpl service = new DocumentServiceImpl(
                documentMapper,
                knowledgeBaseService,
                uploadDir.toString(),
                20 * 1024 * 1024L
        );
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "notes.txt",
                "text/plain",
                "hello".getBytes()
        );

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.create(file, 4L, 7L)
        );

        assertSame(mapperFailure, exception.getCause());
        try (var storedFiles = Files.list(uploadDir)) {
            assertEquals(0L, storedFiles.count());
        }
    }
}
