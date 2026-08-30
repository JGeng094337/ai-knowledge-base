package org.example.aiknowledgebase.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.aiknowledgebase.dto.AiHealthResponse;
import org.example.aiknowledgebase.dto.AgentChatRequest;
import org.example.aiknowledgebase.dto.AgentChatResponse;
import org.example.aiknowledgebase.dto.DocumentProcessResponse;
import org.example.aiknowledgebase.entity.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RequestCallback;
import org.springframework.web.client.ResponseExtractor;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Java 后端调用 Python AI 服务的客户端。
 *
 * 使用 RestTemplate（而非 RestClient），因为 RestClient + Map body +
 * Spring Boot 3.5.14 存在 POST 请求体序列化兼容问题，会导致 body 为空。
 */
@Component
public class AiServiceClient {

    private static final Logger log = LoggerFactory.getLogger(AiServiceClient.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final AiServiceExceptionTranslator exceptionTranslator;

    public AiServiceClient(
            @Qualifier("aiServiceRestTemplate") RestTemplate restTemplate,
            ObjectMapper objectMapper,
            @Value("${ai.service.base-url:http://127.0.0.1:8000}") String baseUrl,
            AiServiceExceptionTranslator exceptionTranslator
    ) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
        this.exceptionTranslator = exceptionTranslator;
    }

    public AiHealthResponse health() {
        return restTemplate.getForObject(baseUrl + "/health", AiHealthResponse.class);
    }

    /** 调用由 LangGraph 编排的内部非流式问答接口。 */
    public AgentChatResponse agentChat(AgentChatRequest request) {
        log.info("[AiServiceClient] 调 Python /agent/chat, messageCount={}, kbId={}",
                request.messages().size(), request.kbId());
        return post("/agent/chat", request, AgentChatResponse.class);
    }

    public DocumentProcessResponse processDocument(Document document) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("file_path", document.getFilePath());
        body.put("kb_id", document.getKbId());
        body.put("document_id", document.getId());
        body.put("original_name", document.getOriginalName());
        log.info("调用Python文档处理接口，知识库ID={}，文档ID={}，原始文件名={}",
                document.getKbId(), document.getId(), document.getOriginalName());
        return post("/documents/process", body, DocumentProcessResponse.class);
    }

    public void deleteDocumentVectors(Long documentId, Long kbId) {
        log.info("调用Python文档向量删除接口，知识库ID={}，文档ID={}", kbId, documentId);
        restTemplate.delete(
                baseUrl + "/documents/{documentId}/vectors?kb_id={kbId}",
                documentId,
                kbId
        );
    }

    /** 阻塞读取Python Agent SSE，并把通过协议校验的事件交给业务监听器。 */
    public void agentChatStream(AgentChatRequest request, AgentStreamListener listener) {
        log.info("[AiServiceClient] 调 Python /agent/chat/stream, messageCount={}, kbId={}",
                request.messages().size(), request.kbId());
        try {
            RequestCallback requestCallback = clientRequest -> {
                clientRequest.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                clientRequest.getHeaders().setAccept(java.util.List.of(MediaType.TEXT_EVENT_STREAM));
                objectMapper.writeValue(clientRequest.getBody(), request);
            };
            ResponseExtractor<Void> responseExtractor = response -> {
                readAgentStream(response.getBody(), listener);
                return null;
            };
            restTemplate.execute(
                    baseUrl + "/agent/chat/stream",
                    HttpMethod.POST,
                    requestCallback,
                    responseExtractor
            );
        } catch (HttpStatusCodeException exception) {
            throw exceptionTranslator.translate(exception);
        } catch (ResourceAccessException exception) {
            throw exceptionTranslator.translate(exception);
        }
    }

    private void readAgentStream(java.io.InputStream body, AgentStreamListener listener) throws java.io.IOException {
        AiStreamProtocol protocol = new AiStreamProtocol(objectMapper);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring("data:".length()).trim();
                if (data.isEmpty()) {
                    continue;
                }
                AiStreamProtocol.Event event = protocol.accept(data);
                switch (event.kind()) {
                    case METADATA -> listener.onMetadata(event.metadata());
                    case TOKEN -> listener.onToken(event.token());
                    case ERROR -> {
                        log.warn("Python Agent SSE返回错误帧，公开响应已固定脱敏");
                        throw new org.example.aiknowledgebase.common.BusinessException(
                                org.springframework.http.HttpStatus.BAD_GATEWAY,
                                "AI流式请求失败"
                        );
                    }
                    case DONE -> listener.onDone();
                }
                if (event.kind() == AiStreamProtocol.EventKind.DONE) {
                    break;
                }
            }
        }
        protocol.finishOnEof();
    }

    /** 包装成 JSON 请求体 */
    private <T> HttpEntity<T> jsonEntity(T body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    private <T> T post(String path, Object body, Class<T> responseType) {
        try {
            return restTemplate.postForObject(baseUrl + path, jsonEntity(body), responseType);
        } catch (HttpStatusCodeException exception) {
            throw exceptionTranslator.translate(exception);
        } catch (ResourceAccessException exception) {
            throw exceptionTranslator.translate(exception);
        }
    }

}
