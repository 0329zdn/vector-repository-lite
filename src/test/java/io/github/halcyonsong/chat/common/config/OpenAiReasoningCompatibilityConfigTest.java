package io.github.halcyonsong.chat.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.model.ModelOptionsUtils;
import org.springframework.ai.openai.api.OpenAiApi;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 OpenAiReasoningCompatibilityConfig 注册的 mixin 能把 OpenRouter 风格的
 * reasoning 字段解析进 reasoningContent（流式 delta 与非流式 message 两种形态）。
 */
class OpenAiReasoningCompatibilityConfigTest {

    private final OpenAiReasoningCompatibilityConfig config = new OpenAiReasoningCompatibilityConfig();

    @Test
    void deserializesOpenRouterStyleReasoningInStreamingDelta() {
        config.registerReasoningAliasModule();

        String json = """
                {"id":"chunk-1","object":"chat.completion.chunk","choices":[{"index":0,
                "delta":{"role":"assistant","reasoning":"1. 先分析问题"},"finish_reason":null}]}
                """;

        OpenAiApi.ChatCompletionChunk chunk =
                ModelOptionsUtils.jsonToObject(json, OpenAiApi.ChatCompletionChunk.class);

        assertThat(chunk).isNotNull();
        assertThat(chunk.choices()).isNotEmpty();
        assertThat(chunk.choices().get(0).delta().reasoningContent()).isEqualTo("1. 先分析问题");
    }

    @Test
    void stillSupportsDeepSeekStyleReasoningContent() {
        config.registerReasoningAliasModule();

        String json = """
                {"id":"chunk-2","object":"chat.completion.chunk","choices":[{"index":0,
                "delta":{"role":"assistant","reasoning_content":"思考内容"},"finish_reason":null}]}
                """;

        OpenAiApi.ChatCompletionChunk chunk =
                ModelOptionsUtils.jsonToObject(json, OpenAiApi.ChatCompletionChunk.class);

        assertThat(chunk.choices().get(0).delta().reasoningContent()).isEqualTo("思考内容");
    }

    @Test
    void deserializesOpenRouterStyleReasoningInNonStreamingMessage() {
        config.registerReasoningAliasModule();

        String json = """
                {"id":"resp-1","object":"chat.completion","choices":[{"index":0,
                "message":{"role":"assistant","content":"答案是 2","reasoning":"用户问 1+1"},
                "finish_reason":"stop"}]}
                """;

        OpenAiApi.ChatCompletion response =
                ModelOptionsUtils.jsonToObject(json, OpenAiApi.ChatCompletion.class);

        assertThat(response.choices().get(0).message().reasoningContent()).isEqualTo("用户问 1+1");
    }
}
