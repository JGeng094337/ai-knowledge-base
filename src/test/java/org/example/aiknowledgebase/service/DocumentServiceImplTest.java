package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.entity.Document;
import org.example.aiknowledgebase.mapper.DocumentMapper;
import org.example.aiknowledgebase.service.impl.DocumentServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentCaptor;

@ExtendWith(OutputCaptureExtension.class)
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

    @Test
    void logsCompensationDeleteFailureInChinese(CapturedOutput output) {
        DocumentMapper documentMapper = mock(DocumentMapper.class);
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        when(documentMapper.insert(any(Document.class)))
                .thenThrow(new RuntimeException("mysql insert failed"));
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
        ) {
            @Override
            public void transferTo(Path destination) throws java.io.IOException {
                Files.createDirectories(destination);
                Files.writeString(destination.resolve("child.txt"), "keep directory non-empty");
            }
        };

        assertThrows(BusinessException.class, () -> service.create(file, 4L, 7L));

        assertThat(output)
                .contains("上传补偿删除失败，目标路径=")
                .contains("DirectoryNotEmptyException");
    }

    @Test
    void createsDocumentWithPendingStatus() {
        DocumentMapper documentMapper = mock(DocumentMapper.class);
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        DocumentServiceImpl service = new DocumentServiceImpl(
                documentMapper,
                knowledgeBaseService,
                uploadDir.toString(),
                20 * 1024 * 1024L
        );
        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.txt", "text/plain", "hello".getBytes()
        );

        service.create(file, 4L, 7L);

        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(documentMapper).insert(captor.capture());
        assertEquals("pending", captor.getValue().getStatus());
    }
}
