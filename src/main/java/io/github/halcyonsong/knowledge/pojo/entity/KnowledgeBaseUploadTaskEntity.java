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
@TableName("kb_upload_task")
public class KnowledgeBaseUploadTaskEntity {

    @TableId(value = "task_id", type = IdType.INPUT)
    private String taskId;

    private String knowledgeBaseId;

    private String fileName;

    private String status;

    private String message;

    private String errorMessage;

    private Integer totalChunks;

    private Integer processedChunks;

    private Integer batchSize;

    private Integer currentBatch;

    private Integer totalBatches;

    private Long startTime;

    private Long finishTime;

    private Long expireAt;
}
