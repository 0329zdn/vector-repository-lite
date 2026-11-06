package io.github.halcyonsong.knowledge.service.support.vector;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.halcyonsong.knowledge.common.constants.KnowledgeMetadataConstants;
import io.github.halcyonsong.knowledge.mapper.KbVectorMapper;
import io.github.halcyonsong.knowledge.pojo.entity.KbVectorEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.observation.conventions.VectorStoreProvider;
import org.springframework.ai.observation.conventions.VectorStoreSimilarityMetric;
import org.springframework.ai.vectorstore.AbstractVectorStoreBuilder;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.converter.SimpleVectorStoreFilterExpressionConverter;
import org.springframework.ai.vectorstore.observation.AbstractObservationVectorStore;
import org.springframework.ai.vectorstore.observation.VectorStoreObservationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.util.StringUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * 基于 SQLite 的向量存储实现。
 *
 * <p>向量以 float32 小端字节序保存到 BLOB 列中，检索时先按 knowledgeBaseId 做 SQL 预过滤，
 * 再在内存中计算余弦相似度。数据量较大时可以把预过滤结果进一步收窄到 taskId。</p>
 */
public class SqliteVectorStore extends AbstractObservationVectorStore {

    private static final Logger log = LoggerFactory.getLogger(SqliteVectorStore.class);

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String COLLECTION_NAME = "kb_vector";

    private final KbVectorMapper kbVectorMapper;

    private final ExpressionParser expressionParser = new SpelExpressionParser();

    private final SimpleVectorStoreFilterExpressionConverter filterExpressionConverter =
            new SimpleVectorStoreFilterExpressionConverter();

    private SqliteVectorStore(Builder builder, KbVectorMapper kbVectorMapper) {
        super(builder);
        this.kbVectorMapper = kbVectorMapper;
    }

    public static Builder builder(EmbeddingModel embeddingModel, KbVectorMapper kbVectorMapper) {
        return new Builder(embeddingModel, kbVectorMapper);
    }

    @Override
    public void doAdd(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return;
        }

        for (Document document : documents) {
            float[] embedding = this.embeddingModel.embed(document);
            if (embedding == null || embedding.length == 0) {
                throw new IllegalStateException("EmbeddingModel 返回了空向量, documentId=" + document.getId());
            }
            kbVectorMapper.upsert(toEntity(document, embedding));
        }
    }

    @Override
    public void doDelete(List<String> idList) {
        if (idList == null || idList.isEmpty()) {
            return;
        }
        kbVectorMapper.deleteBatchIds(idList);
    }

    @Override
    protected void doDelete(Filter.Expression filterExpression) {
        if (filterExpression == null) {
            return;
        }

        // 常见场景是单个等值条件，直接下推到 SQL
        String knowledgeBaseId = extractSingleEqValue(filterExpression, KnowledgeMetadataConstants.KNOWLEDGE_BASE_ID);
        if (knowledgeBaseId != null) {
            kbVectorMapper.deleteByKnowledgeBaseId(knowledgeBaseId);
            return;
        }

        String taskId = extractSingleEqValue(filterExpression, KnowledgeMetadataConstants.TASK_ID);
        if (taskId != null) {
            kbVectorMapper.deleteByTaskId(taskId);
            return;
        }

        // 复杂表达式：先筛选出匹配的 id，再批量删除
        Predicate<Map<String, Object>> predicate = buildFilterPredicate(filterExpression);
        List<String> matchedIds = kbVectorMapper.selectAllVectors().stream()
                .filter(entity -> predicate.test(toMetadata(entity)))
                .map(KbVectorEntity::getId)
                .toList();
        if (!matchedIds.isEmpty()) {
            kbVectorMapper.deleteBatchIds(matchedIds);
        }
    }

    @Override
    public List<Document> doSimilaritySearch(SearchRequest request) {
        if (request == null || !StringUtils.hasText(request.getQuery())) {
            return List.of();
        }

        float[] queryEmbedding = this.embeddingModel.embed(request.getQuery());
        if (queryEmbedding == null || queryEmbedding.length == 0) {
            return List.of();
        }

        String knowledgeBaseId = extractSingleEqValue(
                request.getFilterExpression(),
                KnowledgeMetadataConstants.KNOWLEDGE_BASE_ID
        );
        List<KbVectorEntity> candidates = knowledgeBaseId == null
                ? kbVectorMapper.selectAllVectors()
                : kbVectorMapper.selectByKnowledgeBaseId(knowledgeBaseId);
        if (candidates.isEmpty()) {
            return List.of();
        }

        Predicate<Map<String, Object>> filterPredicate = request.hasFilterExpression()
                ? buildFilterPredicate(request.getFilterExpression())
                : metadata -> true;

        List<Document> documents = candidates.stream()
                .filter(entity -> filterPredicate.test(toMetadata(entity)))
                .map(entity -> toScoredDocument(entity, queryEmbedding))
                .filter(Objects::nonNull)
                .filter(document -> document.getScore() != null
                        && document.getScore() >= request.getSimilarityThreshold())
                .sorted(Comparator.comparing(Document::getScore).reversed())
                .limit(request.getTopK())
                .toList();

        if (log.isDebugEnabled()) {
            log.debug("vector search, knowledgeBaseId={}, candidates={}, returned={}, topK={}, threshold={}",
                    knowledgeBaseId, candidates.size(), documents.size(),
                    request.getTopK(), request.getSimilarityThreshold());
            for (Document document : documents) {
                log.debug("vector search hit, score={}, id={}, content={}",
                        document.getScore(), document.getId(),
                        document.getText() == null ? null : document.getText().substring(0, Math.min(60, document.getText().length())));
            }
        }
        return documents;
    }

    @Override
    public VectorStoreObservationContext.Builder createObservationContextBuilder(String operationName) {
        // 不要在这里调用 embeddingModel.dimensions()：
        // 部分实现会为了探测维度而发起一次远程 embedding 请求，删除操作不应触发模型调用。
        return VectorStoreObservationContext.builder(VectorStoreProvider.SIMPLE.value(), operationName)
                .collectionName(COLLECTION_NAME)
                .similarityMetric(VectorStoreSimilarityMetric.COSINE.value());
    }

    private Document toScoredDocument(KbVectorEntity entity, float[] queryEmbedding) {
        float[] embedding = toFloatArray(entity.getEmbedding());
        if (embedding.length == 0) {
            log.warn("skip vector with empty embedding, id={}", entity.getId());
            return null;
        }
        if (embedding.length != queryEmbedding.length) {
            log.warn("skip vector with mismatched dimension, id={}, expected={}, actual={}",
                    entity.getId(), queryEmbedding.length, embedding.length);
            return null;
        }

        double score = cosineSimilarity(queryEmbedding, embedding);
        return Document.builder()
                .id(entity.getId())
                .text(entity.getContent())
                .metadata(toMetadata(entity))
                .score(score)
                .build();
    }

    private Predicate<Map<String, Object>> buildFilterPredicate(Filter.Expression expression) {
        if (expression == null) {
            return metadata -> true;
        }

        String expressionText = filterExpressionConverter.convertExpression(expression);
        Expression parsedExpression = expressionParser.parseExpression(expressionText);

        return metadata -> {
            StandardEvaluationContext context = new StandardEvaluationContext();
            context.setVariable("metadata", metadata);
            Boolean matched = parsedExpression.getValue(context, Boolean.class);
            return Boolean.TRUE.equals(matched);
        };
    }

    /**
     * 只识别“单个等值表达式”。如果外层是 AND/OR 等组合条件则返回 null，
     * 交由内存过滤处理，避免错误地下推成范围过大的删除条件。
     */
    private String extractSingleEqValue(Filter.Expression expression, String key) {
        if (expression == null || expression.type() != Filter.ExpressionType.EQ) {
            return null;
        }
        if (!(expression.left() instanceof Filter.Key filterKey) || !key.equals(filterKey.key())) {
            return null;
        }
        if (!(expression.right() instanceof Filter.Value filterValue)) {
            return null;
        }
        return filterValue.value() instanceof String value ? value : null;
    }

    private KbVectorEntity toEntity(Document document, float[] embedding) {
        Map<String, Object> metadata = document.getMetadata() == null
                ? Map.of()
                : document.getMetadata();

        String knowledgeBaseId = asString(metadata.get(KnowledgeMetadataConstants.KNOWLEDGE_BASE_ID));
        if (!StringUtils.hasText(knowledgeBaseId)) {
            throw new IllegalArgumentException("文档元数据缺少 knowledgeBaseId, documentId=" + document.getId());
        }

        String documentId = StringUtils.hasText(document.getId())
                ? document.getId()
                : UUID.randomUUID().toString();

        return KbVectorEntity.builder()
                .id(documentId)
                .knowledgeBaseId(knowledgeBaseId)
                .taskId(asString(metadata.get(KnowledgeMetadataConstants.TASK_ID)))
                .fileName(asString(metadata.get(KnowledgeMetadataConstants.FILE_NAME)))
                .fileType(asString(metadata.get(KnowledgeMetadataConstants.FILE_TYPE)))
                .chunkIndex(asInteger(metadata.get(KnowledgeMetadataConstants.CHUNK_INDEX)))
                .pageNumber(asInteger(metadata.get(KnowledgeMetadataConstants.PAGE_NUMBER)))
                .slideNumber(asInteger(metadata.get(KnowledgeMetadataConstants.SLIDE_NUMBER)))
                .content(document.getText())
                .embedding(toBytes(embedding))
                .dimension(embedding.length)
                .metadataJson(toJson(metadata))
                .createTime(System.currentTimeMillis())
                .build();
    }

    private Map<String, Object> toMetadata(KbVectorEntity entity) {
        Map<String, Object> metadata = new HashMap<>();
        if (StringUtils.hasText(entity.getMetadataJson())) {
            try {
                metadata.putAll(OBJECT_MAPPER.readValue(
                        entity.getMetadataJson(),
                        new TypeReference<Map<String, Object>>() {
                        }
                ));
            } catch (Exception exception) {
                log.warn("parse metadata_json failed, id={}", entity.getId(), exception);
            }
        }

        putIfNotNull(metadata, KnowledgeMetadataConstants.KNOWLEDGE_BASE_ID, entity.getKnowledgeBaseId());
        putIfNotNull(metadata, KnowledgeMetadataConstants.TASK_ID, entity.getTaskId());
        putIfNotNull(metadata, KnowledgeMetadataConstants.FILE_NAME, entity.getFileName());
        putIfNotNull(metadata, KnowledgeMetadataConstants.FILE_TYPE, entity.getFileType());
        putIfNotNull(metadata, KnowledgeMetadataConstants.CHUNK_INDEX, entity.getChunkIndex());
        putIfNotNull(metadata, KnowledgeMetadataConstants.PAGE_NUMBER, entity.getPageNumber());
        putIfNotNull(metadata, KnowledgeMetadataConstants.SLIDE_NUMBER, entity.getSlideNumber());
        return metadata;
    }

    private void putIfNotNull(Map<String, Object> metadata, String key, Object value) {
        if (value != null) {
            metadata.put(key, value);
        }
    }

    private String toJson(Map<String, Object> metadata) {
        try {
            return OBJECT_MAPPER.writeValueAsString(metadata);
        } catch (Exception exception) {
            throw new IllegalStateException("文档元数据序列化失败", exception);
        }
    }

    private byte[] toBytes(float[] embedding) {
        ByteBuffer buffer = ByteBuffer.allocate(embedding.length * Float.BYTES)
                .order(ByteOrder.LITTLE_ENDIAN);
        buffer.asFloatBuffer().put(embedding);
        return buffer.array();
    }

    private float[] toFloatArray(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length % Float.BYTES != 0) {
            return new float[0];
        }

        float[] embedding = new float[bytes.length / Float.BYTES];
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(embedding);
        return embedding;
    }

    private double cosineSimilarity(float[] left, float[] right) {
        if (left.length != right.length) {
            return 0.0;
        }

        double dot = 0.0;
        double leftNorm = 0.0;
        double rightNorm = 0.0;
        for (int index = 0; index < left.length; index++) {
            dot += (double) left[index] * right[index];
            leftNorm += (double) left[index] * left[index];
            rightNorm += (double) right[index] * right[index];
        }

        if (leftNorm == 0.0 || rightNorm == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm));
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Integer asInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text && StringUtils.hasText(text)) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static final class Builder extends AbstractVectorStoreBuilder<Builder> {

        private final KbVectorMapper kbVectorMapper;

        private Builder(EmbeddingModel embeddingModel, KbVectorMapper kbVectorMapper) {
            super(embeddingModel);
            this.kbVectorMapper = kbVectorMapper;
        }

        @Override
        public SqliteVectorStore build() {
            return new SqliteVectorStore(this, kbVectorMapper);
        }
    }
}
