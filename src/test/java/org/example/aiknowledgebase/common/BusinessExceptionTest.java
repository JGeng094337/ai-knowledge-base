package org.example.aiknowledgebase.common;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertSame;

class BusinessExceptionTest {

    @Test
    void retainsOriginalCause() {
        IOException cause = new IOException("disk denied");

        BusinessException exception = new BusinessException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "文件上传失败",
                cause
        );

        assertSame(cause, exception.getCause());
    }
}
