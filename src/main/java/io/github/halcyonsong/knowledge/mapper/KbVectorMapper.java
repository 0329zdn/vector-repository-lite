package io.github.halcyonsong.knowledge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.halcyonsong.knowledge.pojo.entity.KbVectorEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.type.ByteArrayTypeHandler;

import java.util.List;

@Mapper
public interface KbVectorMapper extends BaseMapper<KbVectorEntity> {

    @Insert("""
            INSERT OR REPLACE INTO kb_vector (
                id, knowledge_base_id, task_id, file_name, file_type,
                chunk_index, page_number, slide_number, content, embedding,
                dimension, metadata_json, create_time
            ) VALUES (
                #{id}, #{knowledgeBaseId}, #{taskId}, #{fileName}, #{fileType},
                #{chunkIndex}, #{pageNumber}, #{slideNumber}, #{content}, #{embedding},
                #{dimension}, #{metadataJson}, #{createTime}
            )
            """)
    int upsert(KbVectorEntity entity);

    @Select("""
            SELECT id, knowledge_base_id, task_id, file_name, file_type,
                   chunk_index, page_number, slide_number, content, embedding,
                   dimension, metadata_json, create_time
            FROM kb_vector
            WHERE knowledge_base_id = #{knowledgeBaseId}
            """)
    @Results(id = "kbVectorResult", value = {
            // SQLite JDBC 不支持 ResultSet.getBlob()，必须显式使用 ByteArrayTypeHandler
            @Result(column = "embedding", property = "embedding", typeHandler = ByteArrayTypeHandler.class)
    })
    List<KbVectorEntity> selectByKnowledgeBaseId(@Param("knowledgeBaseId") String knowledgeBaseId);

    @Select("""
            SELECT id, knowledge_base_id, task_id, file_name, file_type,
                   chunk_index, page_number, slide_number, content, embedding,
                   dimension, metadata_json, create_time
            FROM kb_vector
            """)
    @ResultMap("kbVectorResult")
    List<KbVectorEntity> selectAllVectors();

    @Delete("DELETE FROM kb_vector WHERE knowledge_base_id = #{knowledgeBaseId}")
    int deleteByKnowledgeBaseId(@Param("knowledgeBaseId") String knowledgeBaseId);

    @Delete("DELETE FROM kb_vector WHERE task_id = #{taskId}")
    int deleteByTaskId(@Param("taskId") String taskId);
}
