package io.github.halcyonsong.knowledge.common.config;

import io.github.halcyonsong.knowledge.mapper.KbVectorMapper;
import io.github.halcyonsong.knowledge.service.support.vector.SqliteVectorStore;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SqliteVectorStoreConfig {

    @Bean
    public VectorStore sqliteVectorStore(EmbeddingModel embeddingModel, KbVectorMapper kbVectorMapper) {
        return SqliteVectorStore.builder(embeddingModel, kbVectorMapper).build();
    }
}
