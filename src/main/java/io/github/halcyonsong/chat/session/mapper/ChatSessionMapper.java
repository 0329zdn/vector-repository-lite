package io.github.halcyonsong.chat.session.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.halcyonsong.chat.session.pojo.entity.ChatSessionEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface ChatSessionMapper extends BaseMapper<ChatSessionEntity> {

    /**
     * 新建或更新会话。更新时保留 create_time 与 summary_cursor，
     * 避免普通的重命名/更新时间操作覆盖摘要游标。
     */
    @Insert("""
            INSERT INTO chat_session (session_id, title, summary_cursor, create_time, update_time)
            VALUES (#{sessionId}, #{title}, COALESCE(#{summaryCursor}, 0), #{createTime}, #{updateTime})
            ON CONFLICT(session_id) DO UPDATE SET
                title = excluded.title,
                update_time = excluded.update_time
            """)
    int upsert(ChatSessionEntity entity);

    @Select("""
            SELECT session_id, title, summary_cursor, create_time, update_time
            FROM chat_session
            ORDER BY update_time DESC
            LIMIT #{limit}
            """)
    List<ChatSessionEntity> selectRecent(@Param("limit") long limit);

    @Update("""
            UPDATE chat_session
            SET summary_cursor = #{cursor}
            WHERE session_id = #{sessionId}
            """)
    int updateSummaryCursor(@Param("sessionId") String sessionId, @Param("cursor") int cursor);
}
