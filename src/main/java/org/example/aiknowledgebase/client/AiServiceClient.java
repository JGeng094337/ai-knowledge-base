package org.example.aiknowledgebase.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.aiknowledgebase.dto.AiChatRequest;
import org.example.aiknowledgebase.dto.AiChatResponse;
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
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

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

    public AiChatResponse chat(AiChatRequest request) {
        Map<String, Object> body = toBodyMap(request);
        log.info("[AiServiceClient] 调 Python /chat, kbId={}", request.kbId());
        return post("/chat", body, AiChatResponse.class);
    }

    public AiChatResponse chatRag(AiChatRequest request) {
        Map<String, Object> body = toBodyMap(request);
        log.info("[AiServiceClient] 调 Python /chat/rag, kbId={}", request.kbId());
        return post("/chat/rag", body, AiChatResponse.class);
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

    /**
     * 流式聊天接口：Java 作为中转层，把 Python SSE 流转发给前端。
     *
     * KNOWLEDGE_POINT: SSE 转发
     * 1. Python /chat/stream 持续返回 data: xxx\n\n。
     * 2. Java 用 RestTemplate 读取每一行。
     * 3. Java 再用 SseEmitter.send(...) 推给前端。
     *
     * 为什么要异步：
     * Controller 线程应该尽快返回 SseEmitter，真正的长连接读取放到后台线程执行。
     */
    public SseEmitter chatStream(AiChatRequest request) {
        SseEmitter emitter = new SseEmitter(0L);
        Map<String, Object> body = toBodyMap(request);
        log.info("[AiServiceClient] 调 Python /chat/stream, kbId={}", request.kbId());

        CompletableFuture.runAsync(() -> {
            AtomicBoolean errorEventSent = new AtomicBoolean(false);
            try {
                RequestCallback requestCallback = clientRequest -> {
                    clientRequest.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                    clientRequest.getHeaders().setAccept(java.util.List.of(MediaType.TEXT_EVENT_STREAM));
                    objectMapper.writeValue(clientRequest.getBody(), body);
                };

                ResponseExtractor<Void> responseExtractor = response -> {
                    AiStreamProtocol protocol = new AiStreamProtocol(objectMapper);
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(response.getBody(), StandardCharsets.UTF_8)
                    )) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (!line.startsWith("data:")) {
                                continue;
                            }
                            String data = line.substring("data:".length()).trim();
                            if (data.isEmpty()) {
                                continue;
                            }
                            AiStreamProtocol.EventKind kind = protocol.accept(data);
                            if (kind == AiStreamProtocol.EventKind.ERROR) {
                                emitter.send(SseEmitter.event().name("error").data(protocol.errorMessage()));
                                errorEventSent.set(true);
                                break;
                            }
                            emitter.send(SseEmitter.event().data(data));
                            if (kind == AiStreamProtocol.EventKind.DONE) {
                                break;
                            }
                        }
                    }
                    protocol.finishOnEof();
                    return null;
                };

                restTemplate.execute(
                        baseUrl + "/chat/stream",
                        HttpMethod.POST,
                        requestCallback,
                        responseExtractor
                );
                emitter.complete();
            } catch (Exception e) {
                log.error("[AiServiceClient] Python /chat/stream 转发失败", e);
                if (!errorEventSent.get()) {
                    try {
                        emitter.send(SseEmitter.event().name("error").data(safeStreamMessage(e)));
                        errorEventSent.set(true);
                    } catch (Exception sendFailure) {
                        log.error("[AiServiceClient] SSE错误事件发送失败", sendFailure);
                    }
                }
                emitter.complete();
            }
        });

        return emitter;
    }

    private Map<String, Object> toBodyMap(AiChatRequest request) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("message", request.message());
        if (request.kbId() != null) {
            map.put("kb_id", request.kbId());
        }
        return map;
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

    private String safeStreamMessage(Exception exception) {
        if (exception instanceof org.example.aiknowledgebase.common.BusinessException businessException) {
            return businessException.getMessage();
        }
        if (exception instanceof HttpStatusCodeException statusException) {
            return exceptionTranslator.translate(statusException).getMessage();
        }
        if (exception instanceof ResourceAccessException accessException) {
            return exceptionTranslator.translate(accessException).getMessage();
        }
        return "AI流式请求失败";
    }
}
