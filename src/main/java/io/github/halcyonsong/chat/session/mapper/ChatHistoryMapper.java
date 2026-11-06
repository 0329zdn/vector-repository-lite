package io.github.halcyonsong.chat.session.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.halcyonsong.chat.session.pojo.entity.ChatHistoryEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ChatHistoryMapper extends BaseMapper<ChatHistoryEntity> {

    @Select("""
            SELECT id, session_id, role, content, status, create_time
            FROM chat_history
            WHERE session_id = #{sessionId}
            ORDER BY id ASC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<ChatHistoryEntity> selectPage(@Param("sessionId") String sessionId,
                                       @Param("limit") int limit,
                                       @Param("offset") long offset);

    @Select("""
            SELECT id, session_id, role, content, status, create_time
            FROM chat_history
            WHERE session_id = #{sessionId}
            ORDER BY id ASC
            """)
    List<ChatHistoryEntity> selectAllBySession(@Param("sessionId") String sessionId);
}
