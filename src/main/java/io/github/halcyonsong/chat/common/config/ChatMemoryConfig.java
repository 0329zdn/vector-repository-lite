package io.github.halcyonsong.chat.common.config;

import io.github.halcyonsong.chat.common.constants.ChatMemoryConstants;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 底层记忆仓库由 Spring AI 的 JDBC Starter 自动装配（JdbcChatMemoryRepository），
 * 这里只负责配置窗口大小。
 */
@Configuration
public class ChatMemoryConfig {

    @Bean
    public MessageWindowChatMemory messageWindowChatMemory(ChatMemoryRepository chatMemoryRepository) {
        return MessageWindowChatMemory.builder()
                // 底层记忆存储仓库
                .chatMemoryRepository(chatMemoryRepository)
                // 单个会话最多保留多少条消息，超过窗口会滚动淘汰旧消息
                .maxMessages(ChatMemoryConstants.MEMORY_MAX_MESSAGES)
                .build();
    }
}
