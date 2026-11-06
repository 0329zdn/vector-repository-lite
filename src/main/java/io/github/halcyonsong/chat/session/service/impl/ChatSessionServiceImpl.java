package io.github.halcyonsong.chat.session.service.impl;

import io.github.halcyonsong.chat.common.constants.ChatHistoryConstants;
import io.github.halcyonsong.chat.session.pojo.vo.ChatHistoryMessageVO;
import io.github.halcyonsong.chat.session.pojo.vo.ChatHistoryPageVO;
import io.github.halcyonsong.chat.session.pojo.vo.SessionVO;
import io.github.halcyonsong.chat.session.service.ChatSessionService;
import io.github.halcyonsong.chat.session.service.support.history.ChatHistoryStore;
import io.github.halcyonsong.chat.session.service.support.session.ChatSessionRollbackSupport;
import io.github.halcyonsong.chat.session.service.support.session.ChatSessionStore;
import io.github.halcyonsong.chat.sum.service.ChatSummaryService;
import io.github.halcyonsong.common.enums.ResultCodeEnum;
import io.github.halcyonsong.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;


@Service
@RequiredArgsConstructor
public class ChatSessionServiceImpl implements ChatSessionService {

    private static final String DEFAULT_TITLE = "untitled";

    private final ChatMemoryRepository chatMemoryRepository;
    private final ChatSessionStore chatSessionStore;
    private final ChatHistoryStore chatHistoryStore;
    private final ChatSessionRollbackSupport chatSessionRollbackSupport;
    private final ChatSummaryService chatSummaryService;

    @Override // 创建会话方法
    public SessionVO createSession() {
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        LocalDateTime now = LocalDateTime.now();

        SessionVO sessionVO = new SessionVO();
        sessionVO.setSessionId(sessionId);
        sessionVO.setTitle(DEFAULT_TITLE);
        sessionVO.setCreateTime(now);
        sessionVO.setUpdateTime(now);
        // 保存会话信息
        chatSessionStore.saveSession(sessionVO);

        return sessionVO;
    }

    @Override // 获取会话列表方法
    public List<SessionVO> listSessions() {
        // 按最近活跃时间倒序一次查询，避免逐条读取的 N+1 问题
        return chatSessionStore.listSessions(100L);
    }

    @Override // 获取会话信息方法
    public SessionVO getSession(String sessionId) {
        return chatSessionStore.getSession(sessionId);
    }

    @Override // 更新会话方法
    public void touchSession(String sessionId) {
        SessionVO sessionVO = getSession(sessionId);
        if (sessionVO == null) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        sessionVO.setUpdateTime(now);
        // 重新写入，覆盖更新
        chatSessionStore.saveSession(sessionVO);
    }

    @Override // 删除会话方法
    public boolean deleteSession(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return false;
        }

        // 先删子表数据，再删会话本身；外键级联作为兜底
        chatMemoryRepository.deleteByConversationId(sessionId);
        chatHistoryStore.deleteHistory(sessionId);
        chatSummaryService.clearSessionSummaries(sessionId);
        return chatSessionStore.deleteSession(sessionId);
    }

    @Override // 重命名会话方法
    public SessionVO renameSession(String sessionId, String title) {
        if (!StringUtils.hasText(sessionId)) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "sessionId 不能为空");
        }
        if (!StringUtils.hasText(title)) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "title 不能为空");
        }

        SessionVO sessionVO = getSession(sessionId);
        if (sessionVO == null) {
            throw new BusinessException(ResultCodeEnum.NOT_FOUND.getCode(), "会话不存在: " + sessionId);
        }

        String trimmedTitle = title.trim();
        if (trimmedTitle.length() > 100) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "title 长度不能超过 100");
        }

        LocalDateTime now = LocalDateTime.now();
        sessionVO.setTitle(trimmedTitle);
        sessionVO.setUpdateTime(now);

        chatSessionStore.saveSession(sessionVO);

        return sessionVO;
    }

    @Override
    public ChatHistoryPageVO listHistory(String sessionId, Integer beforeIndex) {
        if (!StringUtils.hasText(sessionId)) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "sessionId 不能为空");
        }

        if (beforeIndex != null && beforeIndex < 0) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "beforeIndex 不能小于 0");
        }

        SessionVO sessionVO = getSession(sessionId);
        if (sessionVO == null) {
            throw new BusinessException(ResultCodeEnum.NOT_FOUND.getCode(), "会话不存在: " + sessionId);
        }

        return chatHistoryStore.listHistory(sessionId, beforeIndex);
    }

    @Override
    public ChatHistoryPageVO rollbackLastRound(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "sessionId 不能为空");
        }

        SessionVO sessionVO = getSession(sessionId);
        if (sessionVO == null) {
            throw new BusinessException(ResultCodeEnum.NOT_FOUND.getCode(), "会话不存在: " + sessionId);
        }

        // 回滚最近的一轮对话
        List<ChatHistoryMessageVO> remainingHistory = chatSessionRollbackSupport.rollbackLastRound(sessionId);
        // 精确回滚摘要，并把游标小幅回退，给下一次摘要重建留空间
        chatSummaryService.realignAfterHistoryShrink(sessionId, remainingHistory.size());
        // 更新会话时间戳
        LocalDateTime now = LocalDateTime.now();
        sessionVO.setUpdateTime(now);
        chatSessionStore.saveSession(sessionVO);
        // 更新会话游标
        long total = remainingHistory.size();
        int start = Math.max(0, remainingHistory.size() - ChatHistoryConstants.HISTORY_PAGE_SIZE);
        List<ChatHistoryMessageVO> records = remainingHistory.subList(start, remainingHistory.size());

        Integer nextCursor = start > 0 ? start : null;

        return ChatHistoryPageVO.builder()
                .records(records)
                .nextCursor(nextCursor)
                .hasMore(start > 0)
                .total(total)
                .build();
    }


}