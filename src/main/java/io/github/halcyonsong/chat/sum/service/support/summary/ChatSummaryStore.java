package io.github.halcyonsong.chat.sum.service.support.summary;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.halcyonsong.chat.session.mapper.ChatSessionMapper;
import io.github.halcyonsong.chat.session.pojo.entity.ChatSessionEntity;
import io.github.halcyonsong.chat.sum.mapper.ChatSummaryMapper;
import io.github.halcyonsong.chat.sum.pojo.entity.ChatSummaryEntity;
import io.github.halcyonsong.chat.sum.pojo.vo.ChatSummaryVO;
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
public class ChatSummaryStore {

    private final ChatSummaryMapper chatSummaryMapper;
    private final ChatSessionMapper chatSessionMapper;

    // 追加摘要
    public void appendSummary(String sessionId, ChatSummaryVO summary) {
        validateSessionId(sessionId);
        if (summary == null) {
            throw new IllegalArgumentException("summary 不能为空");
        }

        chatSummaryMapper.insert(toEntity(sessionId, summary));
    }

    // 查询所有摘要
    public List<ChatSummaryVO> listSummaries(String sessionId) {
        validateSessionId(sessionId);

        return chatSummaryMapper.selectBySession(sessionId).stream()
                .map(this::toSummaryVO)
                .toList();
    }

    // 获取压缩游标，游标保存在 chat_session.summary_cursor
    public int getCompressedCursor(String sessionId) {
        validateSessionId(sessionId);

        ChatSessionEntity session = chatSessionMapper.selectById(sessionId);
        if (session == null || session.getSummaryCursor() == null) {
            return 0;
        }
        return Math.max(session.getSummaryCursor(), 0);
    }

    // 保存压缩游标
    public void saveCompressedCursor(String sessionId, int cursor) {
        validateSessionId(sessionId);
        if (cursor < 0) {
            throw new IllegalArgumentException("cursor 不能小于 0");
        }

        chatSessionMapper.updateSummaryCursor(sessionId, cursor);
    }

    // 清除会话摘要及游标
    @Transactional
    public void clearSessionSummary(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return;
        }

        chatSummaryMapper.delete(Wrappers.<ChatSummaryEntity>lambdaQuery()
                .eq(ChatSummaryEntity::getSessionId, sessionId));
        chatSessionMapper.updateSummaryCursor(sessionId, 0);
    }

    // 替换会话摘要
    @Transactional
    public void replaceSummaries(String sessionId, List<ChatSummaryVO> summaries) {
        validateSessionId(sessionId);
        if (summaries == null) {
            throw new IllegalArgumentException("summaries 不能为空");
        }

        chatSummaryMapper.delete(Wrappers.<ChatSummaryEntity>lambdaQuery()
                .eq(ChatSummaryEntity::getSessionId, sessionId));
        for (ChatSummaryVO summary : summaries) {
            chatSummaryMapper.insert(toEntity(sessionId, summary));
        }
    }

    private void validateSessionId(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            throw new IllegalArgumentException("sessionId 不能为空");
        }
    }

    private ChatSummaryEntity toEntity(String sessionId, ChatSummaryVO summary) {
        if (summary.getStartIndex() == null || summary.getEndIndex() == null
                || summary.getMessageCount() == null) {
            throw new IllegalArgumentException("摘要的 startIndex、endIndex、messageCount 不能为空");
        }

        return ChatSummaryEntity.builder()
                .sessionId(sessionId)
                .content(summary.getContent())
                .startIndex(summary.getStartIndex())
                .endIndex(summary.getEndIndex())
                .messageCount(summary.getMessageCount())
                .createTime(toEpochMillis(summary.getCreateTime()))
                .build();
    }

    private ChatSummaryVO toSummaryVO(ChatSummaryEntity entity) {
        return ChatSummaryVO.builder()
                .content(entity.getContent())
                .startIndex(entity.getStartIndex())
                .endIndex(entity.getEndIndex())
                .messageCount(entity.getMessageCount())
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
