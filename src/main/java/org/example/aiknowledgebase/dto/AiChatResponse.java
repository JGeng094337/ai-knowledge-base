package org.example.aiknowledgebase.dto;

import java.util.List;
import java.util.Map;

/**
 * Python /chat 接口返回给 Java 后端的数据结构。
 *
 * 字段名需要和 Python ChatResponse 中的字段名保持一致：
 * - answer
 * - model
 * - source
 * - references
 * - timestamp
 *
 * Spring 的 JSON 反序列化会根据字段名，把 Python 返回的 JSON 转成这个 record。
 */
public record AiChatResponse(
        /**
         * AI 服务返回的回答内容。
         * 当前阶段是 mock 文本；后续会替换成大模型或 RAG 生成的回答。
         */
        String answer,
        /**
         * 模型名称。
         * 例如 deepseek-v4-flash。
         */
        String model,
        /**
         * 回答来源：llm 表示普通大模型回答，rag 表示检索增强回答。
         */
        String source,
        /**
         * RAG 引用来源列表。
         *
         * 为了降低学习阶段的复杂度，这里先用 Map 承接 Python 返回的引用结构；
         * 后续稳定后可以再拆成专门的 Reference DTO。
         */
        List<Map<String, Object>> references,
        /**
         * Python 服务生成响应的时间。
         * 这里用 String 接收，避免 Java 和 Python 时间格式转换过早复杂化。
         */
        String timestamp
) {
}
