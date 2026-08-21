package org.example.aiknowledgebase.common;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTest {

    @Test
    void logsServerBusinessFailureInChineseWithOriginalCause(CapturedOutput output) {
        IOException cause = new IOException("mysql connection failed");
        BusinessException exception = new BusinessException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "文件上传失败",
                cause
        );

        new GlobalExceptionHandler().handleBusiness(exception);

        assertThat(output)
                .contains("业务操作失败：文件上传失败")
                .contains("mysql connection failed");
    }
}
