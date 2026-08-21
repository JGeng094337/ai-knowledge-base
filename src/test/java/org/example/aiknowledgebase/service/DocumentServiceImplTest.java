package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.entity.Document;
import org.example.aiknowledgebase.mapper.DocumentMapper;
import org.example.aiknowledgebase.service.impl.DocumentServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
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
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;

@ExtendWith(OutputCaptureExtension.class)
class DocumentServiceImplTest {

    @BeforeAll
    static void initializeMyBatisEntityMetadata() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), "test"),
                Document.class
        );
    }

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

    @Test
    void claimsOwnedDocumentForProcessingWithConditionalUpdate() {
        DocumentMapper documentMapper = mock(DocumentMapper.class);
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        Document stored = new Document();
        stored.setId(12L);
        stored.setKbId(4L);
        stored.setUserId(7L);
        stored.setStatus("pending");
        when(documentMapper.selectOne(any())).thenReturn(stored);
        when(documentMapper.update(any(), any())).thenReturn(1);
        DocumentServiceImpl service = new DocumentServiceImpl(
                documentMapper, knowledgeBaseService, uploadDir.toString(), 20 * 1024 * 1024L
        );

        Document claimed = service.claimForProcessing(12L, 4L, 7L);

        assertEquals("processing", claimed.getStatus());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<Document>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(documentMapper).update(org.mockito.ArgumentMatchers.isNull(), wrapperCaptor.capture());
        LambdaUpdateWrapper<Document> updateWrapper = wrapperCaptor.getValue();
        assertThat(updateWrapper.getSqlSegment()).contains("IS NULL");
        assertThat(updateWrapper.getParamNameValuePairs().values())
                .contains("pending", "completed", "failed", "processing", 0);
    }

    @Test
    void rejectsProcessingClaimWhenConditionalUpdateAffectsNoRow() {
        DocumentMapper documentMapper = mock(DocumentMapper.class);
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        Document stored = new Document();
        stored.setId(12L);
        when(documentMapper.selectOne(any())).thenReturn(stored);
        when(documentMapper.update(any(), any())).thenReturn(0);
        DocumentServiceImpl service = new DocumentServiceImpl(
                documentMapper, knowledgeBaseService, uploadDir.toString(), 20 * 1024 * 1024L
        );

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.claimForProcessing(12L, 4L, 7L)
        );

        assertEquals(409, exception.getStatus().value());
    }

    @Test
    void claimsDeleteFailedDocumentForDeletion() {
        DocumentMapper documentMapper = mock(DocumentMapper.class);
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        Document stored = new Document();
        stored.setId(12L);
        stored.setUserId(7L);
        stored.setStatus("delete_failed");
        when(documentMapper.selectOne(any())).thenReturn(stored);
        when(documentMapper.update(any(), any())).thenReturn(1);
        DocumentServiceImpl service = new DocumentServiceImpl(
                documentMapper, knowledgeBaseService, uploadDir.toString(), 20 * 1024 * 1024L
        );

        Document claimed = service.claimForDeletion(12L, 7L);

        assertEquals("deleting", claimed.getStatus());
    }

    @Test
    void rejectsDeletionClaimWhenStateConflicts() {
        DocumentMapper documentMapper = mock(DocumentMapper.class);
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        Document stored = new Document();
        stored.setId(12L);
        when(documentMapper.selectOne(any())).thenReturn(stored);
        when(documentMapper.update(any(), any())).thenReturn(0);
        DocumentServiceImpl service = new DocumentServiceImpl(
                documentMapper, knowledgeBaseService, uploadDir.toString(), 20 * 1024 * 1024L
        );

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.claimForDeletion(12L, 7L)
        );

        assertEquals(409, exception.getStatus().value());
    }

    @Test
    void deletesOnlyPhysicalFileInsideUploadDirectory() throws Exception {
        DocumentServiceImpl service = new DocumentServiceImpl(
                mock(DocumentMapper.class), mock(KnowledgeBaseService.class),
                uploadDir.toString(), 20 * 1024 * 1024L
        );
        Path storedFile = Files.writeString(uploadDir.resolve("stored.txt"), "content");
        Document document = new Document();
        document.setFilePath(storedFile.toString());

        service.deletePhysicalFile(document);

        assertEquals(false, Files.exists(storedFile));
    }

    @Test
    void rejectsPhysicalFilePathOutsideUploadDirectory() throws Exception {
        DocumentServiceImpl service = new DocumentServiceImpl(
                mock(DocumentMapper.class), mock(KnowledgeBaseService.class),
                uploadDir.toString(), 20 * 1024 * 1024L
        );
        Path outsideFile = Files.createTempFile("outside-document", ".txt");
        Document document = new Document();
        document.setFilePath(outsideFile.toString());

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.deletePhysicalFile(document)
        );

        assertEquals(500, exception.getStatus().value());
        assertEquals(true, Files.exists(outsideFile));
        Files.deleteIfExists(outsideFile);
    }
}
