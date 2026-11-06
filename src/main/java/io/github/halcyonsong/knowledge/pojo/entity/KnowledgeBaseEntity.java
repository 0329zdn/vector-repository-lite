package io.github.halcyonsong.knowledge.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("knowledge_base")
public class KnowledgeBaseEntity {

    @TableId(value = "knowledge_base_id", type = IdType.INPUT)
    private String knowledgeBaseId;

    private String status;

    private Long createTime;

    private Long updateTime;
}
