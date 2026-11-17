package io.github.halcyonsong.knowledge.service.support.store;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.halcyonsong.knowledge.mapper.KnowledgeBaseUploadTaskMapper;
import io.github.halcyonsong.knowledge.pojo.entity.KnowledgeBaseUploadTaskEntity;
import io.github.halcyonsong.knowledge.pojo.vo.KnowledgeBaseUploadTaskVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.function.Consumer;

@Slf4j
@Component
@RequiredArgsConstructor
public class KnowledgeBaseUploadTaskStore {

    private static final long TASK_TTL_MILLIS = Duration.ofDays(1).toMillis();

    private final KnowledgeBaseUploadTaskMapper knowledgeBaseUploadTaskMapper;

    // 保存任务状态（不存在则插入，存在则更新）
    public void saveTask(KnowledgeBaseUploadTaskVO task) {
        if (task == null || !StringUtils.hasText(task.getTaskId())) {
            throw new IllegalArgumentException("taskId 不能为空");
        }

        KnowledgeBaseUploadTaskEntity entity = toEntity(task);
        KnowledgeBaseUploadTaskEntity existing = knowledgeBaseUploadTaskMapper.selectById(task.getTaskId());
        if (existing == null) {
            knowledgeBaseUploadTaskMapper.insert(entity);
        } else {
            knowledgeBaseUploadTaskMapper.updateById(entity);
        }
    }

    public KnowledgeBaseUploadTaskVO getTask(String taskId) {
        if (!StringUtils.hasText(taskId)) {
            throw new IllegalArgumentException("taskId 不能为空");
        }

        KnowledgeBaseUploadTaskEntity entity = knowledgeBaseUploadTaskMapper.selectById(taskId);
        return entity == null ? null : toTaskVO(entity);
    }

    public void updateTask(String taskId, Consumer<KnowledgeBaseUploadTaskVO> updater) {
        KnowledgeBaseUploadTaskVO task = getTask(taskId);
        if (task == null) {
            throw new IllegalStateException("任务不存在: " + taskId);
        }

        updater.accept(task);
        saveTask(task);
    }

    /**
     * 定期清理超过一天的任务记录，避免任务表无限增长。
     */
    @Scheduled(fixedDelay = 3_600_000L, initialDelay = 600_000L)
    public void cleanupExpiredTasks() {
        long now = System.currentTimeMillis();
        int deleted = knowledgeBaseUploadTaskMapper.delete(
                Wrappers.<KnowledgeBaseUploadTaskEntity>lambdaQuery()
                        .lt(KnowledgeBaseUploadTaskEntity::getExpireAt, now)
        );
        if (deleted > 0) {
            log.info("expired knowledge base upload tasks cleaned, count={}", deleted);
        }
    }

    private KnowledgeBaseUploadTaskEntity toEntity(KnowledgeBaseUploadTaskVO task) {
        Long startTime = toEpochMillis(task.getStartTime());

        return KnowledgeBaseUploadTaskEntity.builder()
                .taskId(task.getTaskId())
                .knowledgeBaseId(task.getKnowledgeBaseId())
                .fileName(task.getFileName())
                .status(task.getStatus())
                .message(task.getMessage())
                .errorMessage(task.getErrorMessage())
                .totalChunks(task.getTotalChunks())
                .processedChunks(task.getProcessedChunks())
                .batchSize(task.getBatchSize())
                .startTime(startTime)
                .finishTime(toEpochMillis(task.getFinishTime()))
                .expireAt(startTime == null ? null : startTime + TASK_TTL_MILLIS)
                .build();
    }

    private KnowledgeBaseUploadTaskVO toTaskVO(KnowledgeBaseUploadTaskEntity entity) {
        Integer batchSize = entity.getBatchSize();
        return KnowledgeBaseUploadTaskVO.builder()
                .taskId(entity.getTaskId())
                .knowledgeBaseId(entity.getKnowledgeBaseId())
                .fileName(entity.getFileName())
                .status(entity.getStatus())
                .message(entity.getMessage())
                .errorMessage(entity.getErrorMessage())
                .totalChunks(entity.getTotalChunks())
                .processedChunks(entity.getProcessedChunks())
                .batchSize(batchSize)
                .currentBatch(ceilDivide(entity.getProcessedChunks(), batchSize))
                .totalBatches(ceilDivide(entity.getTotalChunks(), batchSize))
                .startTime(toLocalDateTime(entity.getStartTime()))
                .finishTime(toLocalDateTime(entity.getFinishTime()))
                .build();
    }

    // a / b 向上取整，任一为空或 b 非正数时返回 null
    private Integer ceilDivide(Integer value, Integer divisor) {
        if (value == null || divisor == null || divisor <= 0) {
            return null;
        }
        return (value + divisor - 1) / divisor;
    }

    private Long toEpochMillis(LocalDateTime time) {
        return time == null ? null : time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private LocalDateTime toLocalDateTime(Long epochMillis) {
        return epochMillis == null
                ? null
                : LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault());
    }
}
