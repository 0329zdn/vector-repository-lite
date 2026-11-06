package io.github.halcyonsong.chat.sum.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.halcyonsong.chat.sum.pojo.entity.ChatSummaryEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ChatSummaryMapper extends BaseMapper<ChatSummaryEntity> {

    @Select("""
            SELECT id, session_id, content, start_index, end_index, message_count, create_time
            FROM chat_summary
            WHERE session_id = #{sessionId}
            ORDER BY id ASC
            """)
    List<ChatSummaryEntity> selectBySession(@Param("sessionId") String sessionId);
}
