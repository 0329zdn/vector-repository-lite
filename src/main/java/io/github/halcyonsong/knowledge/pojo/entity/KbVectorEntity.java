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
@TableName("kb_vector")
public class KbVectorEntity {

    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    private String knowledgeBaseId;

    private String taskId;

    private String fileName;

    private String fileType;

    private Integer chunkIndex;

    private Integer pageNumber;

    private Integer slideNumber;

    private String content;

    private byte[] embedding;

    private Integer dimension;

    private String metadataJson;

    private Long createTime;
}
