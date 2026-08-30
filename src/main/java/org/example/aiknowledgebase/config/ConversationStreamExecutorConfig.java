package org.example.aiknowledgebase.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/** 为阻塞读取Python SSE提供独立、有界的线程与队列。 */
@Configuration
public class ConversationStreamExecutorConfig {

    @Bean(name = "conversationStreamExecutor")
    public ThreadPoolTaskExecutor conversationStreamExecutor(
            @Value("${ai.stream.executor.core-pool-size:4}") int corePoolSize,
            @Value("${ai.stream.executor.max-pool-size:8}") int maxPoolSize,
            @Value("${ai.stream.executor.queue-capacity:32}") int queueCapacity
    ) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("conversation-stream-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(false);
        return executor;
    }
}
