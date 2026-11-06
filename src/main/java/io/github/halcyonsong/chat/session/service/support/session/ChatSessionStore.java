package io.github.halcyonsong.chat.session.service.support.session;

import io.github.halcyonsong.chat.session.mapper.ChatSessionMapper;
import io.github.halcyonsong.chat.session.pojo.entity.ChatSessionEntity;
import io.github.halcyonsong.chat.session.pojo.vo.SessionVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ChatSessionStore {

    private final ChatSessionMapper chatSessionMapper;

    /**
     * 保存会话。新会话执行插入，已存在的会话只更新标题和最近活跃时间，
     * 不会覆盖创建时间和摘要压缩游标。
     */
    public void saveSession(SessionVO sessionVO) {
        if (sessionVO == null || !StringUtils.hasText(sessionVO.getSessionId())) {
            throw new IllegalArgumentException("sessionId 不能为空");
        }

        ChatSessionEntity entity = ChatSessionEntity.builder()
                .sessionId(sessionVO.getSessionId())
                .title(sessionVO.getTitle())
                .createTime(toEpochMillis(sessionVO.getCreateTime()))
                .updateTime(toEpochMillis(sessionVO.getUpdateTime()))
                .build();

        chatSessionMapper.upsert(entity);
    }

    public SessionVO getSession(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return null;
        }

        ChatSessionEntity entity = chatSessionMapper.selectById(sessionId);
        return entity == null ? null : toSessionVO(entity);
    }

    public List<SessionVO> listSessions(long limit) {
        if (limit <= 0) {
            return List.of();
        }
        return chatSessionMapper.selectRecent(limit).stream()
                .map(this::toSessionVO)
                .toList();
    }

    public boolean deleteSession(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return false;
        }
        return chatSessionMapper.deleteById(sessionId) > 0;
    }

    private SessionVO toSessionVO(ChatSessionEntity entity) {
        return new SessionVO(
                entity.getSessionId(),
                entity.getTitle(),
                toLocalDateTime(entity.getCreateTime()),
                toLocalDateTime(entity.getUpdateTime())
        );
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
