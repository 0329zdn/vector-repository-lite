package io.github.halcyonsong.chat.common.config;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.databind.module.SimpleModule;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.model.ModelOptionsUtils;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.util.json.JsonParser;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAI 兼容服务的 reasoning 字段兼容配置。
 *
 * <p>Spring AI 1.1.x 的 OpenAI 模块只反序列化 DeepSeek 风格的 {@code reasoning_content}
 * 字段；部分 OpenAI 兼容网关（如商汤 token.sensenova.cn，OpenRouter 风格）返回的是
 * {@code reasoning} 字段，会被 Jackson 以未知字段丢弃，导致 AssistantMessage 的
 * metadata 中没有 reasoningContent，思考过程无法透传到前端。
 *
 * <p>这里通过给共享 ObjectMapper 注册 mixin，为 ChatCompletionMessage 的
 * reasoningContent 组件增加 {@code reasoning} 别名，两种风格均可解析。
 */
@Slf4j
@Configuration
public class OpenAiReasoningCompatibilityConfig {

    @PostConstruct
    public void registerReasoningAliasModule() {
        SimpleModule module = new SimpleModule("reasoning-field-alias")
                .setMixInAnnotation(OpenAiApi.ChatCompletionMessage.class, ChatCompletionMessageMixin.class);
        // OpenAiApi 的请求/响应 JSON 解析走 ModelOptionsUtils.OBJECT_MAPPER
        ModelOptionsUtils.OBJECT_MAPPER.registerModule(module);
        // 兜底：其他 spring-ai 内部解析使用 JsonParser 的共享 mapper
        JsonParser.getObjectMapper().registerModule(module);
        log.info("registered reasoning field alias module (reasoning -> reasoningContent)");
    }

    abstract static class ChatCompletionMessageMixin {

        @JsonAlias("reasoning")
        public abstract String reasoningContent();
    }
}
