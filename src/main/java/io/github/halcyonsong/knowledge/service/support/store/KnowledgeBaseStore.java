package io.github.halcyonsong.knowledge.service.support.store;

import io.github.halcyonsong.knowledge.common.enums.KnowledgeBaseStatusEnum;
import io.github.halcyonsong.knowledge.mapper.KnowledgeBaseMapper;
import io.github.halcyonsong.knowledge.pojo.entity.KnowledgeBaseEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;

@Component
@RequiredArgsConstructor
public class KnowledgeBaseStore {

    private final KnowledgeBaseMapper knowledgeBaseMapper;

    /**
     * 基于主键唯一性抢占 knowledgeBaseId：
     * 不存在则插入 building 记录；已存在但状态为 failed 时允许重试。
     */
    public boolean tryReserve(String knowledgeBaseId) {
        validateKnowledgeBaseId(knowledgeBaseId);

        long now = System.currentTimeMillis();
        int inserted = knowledgeBaseMapper.insertIfAbsent(KnowledgeBaseEntity.builder()
                .knowledgeBaseId(knowledgeBaseId)
                .status(KnowledgeBaseStatusEnum.BUILDING.getValue())
                .createTime(now)
                .updateTime(now)
                .build());

        if (inserted > 0) {
            return true;
        }

        return knowledgeBaseMapper.updateStatusIfCurrent(
                knowledgeBaseId,
                KnowledgeBaseStatusEnum.FAILED.getValue(),
                KnowledgeBaseStatusEnum.BUILDING.getValue(),
                now
        ) > 0;
    }

    public boolean markReady(String knowledgeBaseId) {
        return markStatus(knowledgeBaseId, KnowledgeBaseStatusEnum.READY);
    }

    public boolean markFailed(String knowledgeBaseId) {
        return markStatus(knowledgeBaseId, KnowledgeBaseStatusEnum.FAILED);
    }

    private boolean markStatus(String knowledgeBaseId, KnowledgeBaseStatusEnum status) {
        if (!StringUtils.hasText(knowledgeBaseId)) {
            return false;
        }

        return knowledgeBaseMapper.updateStatusIfBuilding(
                knowledgeBaseId,
                status.getValue(),
                System.currentTimeMillis()
        ) > 0;
    }

    /**
     * 删除知识库。构建中的知识库不允许删除；不存在时视为幂等成功。
     */
    public boolean removeKnowledgeBase(String knowledgeBaseId) {
        if (!StringUtils.hasText(knowledgeBaseId)) {
            return false;
        }

        int deleted = knowledgeBaseMapper.deleteIfNotBuilding(knowledgeBaseId);
        if (deleted > 0) {
            return true;
        }
        return !exists(knowledgeBaseId);
    }

    public List<String> listKnowledgeBases() {
        return knowledgeBaseMapper.selectIdsByStatus(KnowledgeBaseStatusEnum.READY.getValue());
    }

    public boolean exists(String knowledgeBaseId) {
        if (!StringUtils.hasText(knowledgeBaseId)) {
            return false;
        }
        return knowledgeBaseMapper.selectById(knowledgeBaseId) != null;
    }

    public String getStatus(String knowledgeBaseId) {
        if (!StringUtils.hasText(knowledgeBaseId)) {
            return null;
        }

        KnowledgeBaseEntity entity = knowledgeBaseMapper.selectById(knowledgeBaseId);
        return entity == null ? null : entity.getStatus();
    }

    private void validateKnowledgeBaseId(String knowledgeBaseId) {
        if (!StringUtils.hasText(knowledgeBaseId)) {
            throw new IllegalArgumentException("knowledgeBaseId 不能为空");
        }
    }
}
