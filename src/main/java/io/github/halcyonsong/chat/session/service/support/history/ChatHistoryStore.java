package io.github.halcyonsong.chat.session.service.support.history;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.halcyonsong.chat.common.constants.ChatHistoryConstants;
import io.github.halcyonsong.chat.session.mapper.ChatHistoryMapper;
import io.github.halcyonsong.chat.session.pojo.entity.ChatHistoryEntity;
import io.github.halcyonsong.chat.session.pojo.vo.ChatHistoryMessageVO;
import io.github.halcyonsong.chat.session.pojo.vo.ChatHistoryPageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ChatHistoryStore {

    private final ChatHistoryMapper chatHistoryMapper;

    // 追加对话消息
    public void appendMessage(String sessionId, ChatHistoryMessageVO message) {
        validateSessionId(sessionId);
        if (message == null) {
            throw new IllegalArgumentException("message 不能为空");
        }

        chatHistoryMapper.insert(toEntity(sessionId, message));
    }

    // 删除会话历史
    public void deleteHistory(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return;
        }

        chatHistoryMapper.delete(Wrappers.<ChatHistoryEntity>lambdaQuery()
                .eq(ChatHistoryEntity::getSessionId, sessionId));
    }

    // 分页查询历史消息。beforeIndex 为当前已加载到的最早消息下标。
    public ChatHistoryPageVO listHistory(String sessionId, Integer beforeIndex) {
        validateSessionId(sessionId);

        Long totalValue = chatHistoryMapper.selectCount(Wrappers.<ChatHistoryEntity>lambdaQuery()
                .eq(ChatHistoryEntity::getSessionId, sessionId));
        long total = totalValue == null ? 0L : totalValue;
        if (total <= 0) {
            return emptyPage(0L);
        }

        long endExclusive = beforeIndex == null ? total : Math.min(beforeIndex, total);
        if (endExclusive <= 0) {
            return emptyPage(total);
        }

        long offset = Math.max(0, endExclusive - ChatHistoryConstants.HISTORY_PAGE_SIZE);
        List<ChatHistoryEntity> entityList = chatHistoryMapper.selectPage(
                sessionId,
                ChatHistoryConstants.HISTORY_PAGE_SIZE,
                offset
        );
        if (entityList.isEmpty()) {
            return emptyPage(total);
        }

        List<ChatHistoryMessageVO> historyList = entityList.stream()
                .map(this::toMessageVO)
                .toList();

        boolean hasMore = offset > 0;
        Integer nextCursor = hasMore ? (int) offset : null;

        return ChatHistoryPageVO.builder()
                .records(historyList)
                .nextCursor(nextCursor)
                .hasMore(hasMore)
                .total(total)
                .build();
    }

    // 查询所有历史消息
    public List<ChatHistoryMessageVO> listAllHistory(String sessionId) {
        validateSessionId(sessionId);

        return chatHistoryMapper.selectAllBySession(sessionId).stream()
                .map(this::toMessageVO)
                .toList();
    }

    // 替换会话历史：回滚场景下先删除再整体回写
    @Transactional
    public void replaceHistory(String sessionId, List<ChatHistoryMessageVO> historyList) {
        validateSessionId(sessionId);
        if (historyList == null) {
            throw new IllegalArgumentException("historyList 不能为空");
        }

        deleteHistory(sessionId);
        for (ChatHistoryMessageVO message : historyList) {
            chatHistoryMapper.insert(toEntity(sessionId, message));
        }
    }

    private ChatHistoryPageVO emptyPage(long total) {
        return ChatHistoryPageVO.builder()
                .records(List.of())
                .nextCursor(null)
                .hasMore(false)
                .total(total)
                .build();
    }

    private void validateSessionId(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            throw new IllegalArgumentException("sessionId 不能为空");
        }
    }

    private ChatHistoryEntity toEntity(String sessionId, ChatHistoryMessageVO message) {
        return ChatHistoryEntity.builder()
                .sessionId(sessionId)
                .role(message.getRole())
                .content(message.getContent())
                .status(message.getStatus())
                .createTime(toEpochMillis(message.getCreateTime()))
                .build();
    }

    private ChatHistoryMessageVO toMessageVO(ChatHistoryEntity entity) {
        return ChatHistoryMessageVO.builder()
                .role(entity.getRole())
                .content(entity.getContent())
                .status(entity.getStatus())
                .createTime(toLocalDateTime(entity.getCreateTime()))
                .build();
    }

    private Long toEpochMillis(LocalDateTime time) {
        return time == null ? System.currentTimeMillis() : time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private LocalDateTime toLocalDateTime(Long epochMillis) {
        return epochMillis == null
                ? null
                : LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault());
    }
}
