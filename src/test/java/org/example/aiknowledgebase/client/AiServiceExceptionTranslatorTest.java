package org.example.aiknowledgebase.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.aiknowledgebase.common.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class AiServiceExceptionTranslatorTest {

    private final AiServiceExceptionTranslator translator =
            new AiServiceExceptionTranslator(new ObjectMapper());

    @ParameterizedTest
    @MethodSource("downstreamCases")
    void mapsDownstreamStatusAndCode(int downstreamStatus, String code, int expectedStatus) {
        HttpStatusCodeException source = responseException(
                downstreamStatus,
                "{\"error\":true,\"code\":\"" + code + "\",\"message\":\"safe\"}"
        );

        BusinessException result = translator.translate(source);

        assertEquals(expectedStatus, result.getStatus().value());
        assertEquals("safe", result.getMessage());
        assertSame(source, result.getCause());
    }

    static Stream<Arguments> downstreamCases() {
        return Stream.of(
                Arguments.of(400, "DOCUMENT_INPUT_ERROR", 400),
                Arguments.of(500, "CONFIG_ERROR", 502),
                Arguments.of(500, "EMBEDDING_ERROR", 502),
                Arguments.of(502, "LLM_API_ERROR", 502),
                Arguments.of(503, "VECTOR_STORE_ERROR", 503)
        );
    }

    @Test
    void mapsSocketTimeoutToGatewayTimeout() {
        ResourceAccessException source = new ResourceAccessException(
                "I/O error",
                new SocketTimeoutException("Read timed out")
        );

        BusinessException result = translator.translate(source);

        assertEquals(HttpStatus.GATEWAY_TIMEOUT, result.getStatus());
        assertEquals("AI服务响应超时", result.getMessage());
        assertSame(source, result.getCause());
    }

    @Test
    void mapsConnectionFailureToServiceUnavailable() {
        ResourceAccessException source = new ResourceAccessException(
                "I/O error",
                new ConnectException("Connection refused")
        );

        BusinessException result = translator.translate(source);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, result.getStatus());
        assertEquals("AI服务暂不可用", result.getMessage());
        assertSame(source, result.getCause());
    }

    @Test
    void malformedDownstreamBodyUsesSafeGenericMessage() {
        HttpStatusCodeException source = responseException(500, "D:/secret/internal/path");

        BusinessException result = translator.translate(source);

        assertEquals(HttpStatus.BAD_GATEWAY, result.getStatus());
        assertEquals("AI服务返回错误", result.getMessage());
    }

    private HttpStatusCodeException responseException(int status, String body) {
        HttpStatus httpStatus = HttpStatus.valueOf(status);
        if (httpStatus.is4xxClientError()) {
            return HttpClientErrorException.create(
                    httpStatus,
                    "downstream",
                    HttpHeaders.EMPTY,
                    body.getBytes(StandardCharsets.UTF_8),
                    StandardCharsets.UTF_8
            );
        }
        return HttpServerErrorException.create(
                httpStatus,
                "downstream",
                HttpHeaders.EMPTY,
                body.getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8
        );
    }
}
