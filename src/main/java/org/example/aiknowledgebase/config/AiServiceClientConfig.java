package org.example.aiknowledgebase.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/** Python AI 服务 HTTP 客户端的超时配置。 */
@Configuration
public class AiServiceClientConfig {

    @Bean
    public RestTemplate aiServiceRestTemplate(
            @Value("${ai.service.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${ai.service.read-timeout-ms:120000}") int readTimeoutMs
    ) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return new RestTemplate(factory);
    }
}
