package org.example.aiknowledgebase.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.AiServiceErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;

import java.net.SocketTimeoutException;

/** 把 Python HTTP/网络异常翻译为 Java 对外稳定的业务异常。 */
@Component
public class AiServiceExceptionTranslator {

    private final ObjectMapper objectMapper;

    public AiServiceExceptionTranslator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public BusinessException translate(HttpStatusCodeException exception) {
        HttpStatus downstream = HttpStatus.valueOf(exception.getStatusCode().value());
        HttpStatus outward = downstream == HttpStatus.BAD_REQUEST
                ? HttpStatus.BAD_REQUEST
                : downstream == HttpStatus.SERVICE_UNAVAILABLE
                ? HttpStatus.SERVICE_UNAVAILABLE
                : HttpStatus.BAD_GATEWAY;
        return new BusinessException(outward, safeMessage(exception), exception);
    }

    public BusinessException translate(ResourceAccessException exception) {
        if (hasCause(exception, SocketTimeoutException.class)) {
            return new BusinessException(HttpStatus.GATEWAY_TIMEOUT, "AI服务响应超时", exception);
        }
        return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI服务暂不可用", exception);
    }

    private String safeMessage(HttpStatusCodeException exception) {
        try {
            AiServiceErrorResponse response = objectMapper.readValue(
                    exception.getResponseBodyAsString(),
                    AiServiceErrorResponse.class
            );
            if (response.message() != null && !response.message().isBlank()) {
                return response.message();
            }
        } catch (JsonProcessingException ignored) {
            // 下游原始响应保留在exception中供服务端日志定位，不向客户端泄露。
        }
        return "AI服务返回错误";
    }

    private boolean hasCause(Throwable source, Class<? extends Throwable> expectedType) {
        Throwable current = source;
        while (current != null) {
            if (expectedType.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
