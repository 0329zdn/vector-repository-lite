package io.github.halcyonsong.knowledge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.halcyonsong.knowledge.pojo.entity.KnowledgeBaseEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface KnowledgeBaseMapper extends BaseMapper<KnowledgeBaseEntity> {

    /**
     * 主键不存在时插入，存在时忽略。返回 1 表示抢到了该 knowledgeBaseId。
     */
    @Insert("""
            INSERT OR IGNORE INTO knowledge_base (knowledge_base_id, status, create_time, update_time)
            VALUES (#{knowledgeBaseId}, #{status}, #{createTime}, #{updateTime})
            """)
    int insertIfAbsent(KnowledgeBaseEntity entity);

    @Update("""
            UPDATE knowledge_base
            SET status = #{newStatus}, update_time = #{updateTime}
            WHERE knowledge_base_id = #{knowledgeBaseId} AND status = #{expectedStatus}
            """)
    int updateStatusIfCurrent(@Param("knowledgeBaseId") String knowledgeBaseId,
                              @Param("expectedStatus") String expectedStatus,
                              @Param("newStatus") String newStatus,
                              @Param("updateTime") long updateTime);

    /**
     * 只有构建中的知识库才允许切换到 ready / failed，避免并发任务互相覆盖终态。
     */
    @Update("""
            UPDATE knowledge_base
            SET status = #{newStatus}, update_time = #{updateTime}
            WHERE knowledge_base_id = #{knowledgeBaseId} AND status = 'building'
            """)
    int updateStatusIfBuilding(@Param("knowledgeBaseId") String knowledgeBaseId,
                               @Param("newStatus") String newStatus,
                               @Param("updateTime") long updateTime);

    @Select("""
            SELECT knowledge_base_id
            FROM knowledge_base
            WHERE status = #{status}
            ORDER BY create_time ASC
            """)
    List<String> selectIdsByStatus(@Param("status") String status);

    @Delete("""
            DELETE FROM knowledge_base
            WHERE knowledge_base_id = #{knowledgeBaseId} AND status <> 'building'
            """)
    int deleteIfNotBuilding(@Param("knowledgeBaseId") String knowledgeBaseId);
}
