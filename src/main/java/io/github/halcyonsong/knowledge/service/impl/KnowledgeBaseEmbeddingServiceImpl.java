package io.github.halcyonsong.knowledge.service.impl;

import io.github.halcyonsong.common.enums.ResultCodeEnum;
import io.github.halcyonsong.common.exception.BusinessException;
import io.github.halcyonsong.knowledge.common.constants.KnowledgeMetadataConstants;
import io.github.halcyonsong.knowledge.common.enums.FileTypeEnum;
import io.github.halcyonsong.knowledge.common.enums.KnowledgeBaseStatusEnum;
import io.github.halcyonsong.knowledge.pojo.vo.KnowledgeBaseUploadTaskVO;
import io.github.halcyonsong.knowledge.service.KnowledgeBaseEmbeddingService;
import io.github.halcyonsong.knowledge.service.support.store.KnowledgeBaseStore;
import io.github.halcyonsong.knowledge.service.support.store.KnowledgeBaseUploadTaskStore;
import io.github.halcyonsong.knowledge.service.support.upload.KnowledgeBaseUploadAsyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class KnowledgeBaseEmbeddingServiceImpl implements KnowledgeBaseEmbeddingService {

    private final VectorStore vectorStore;
    private final KnowledgeBaseStore knowledgeBaseStore;
    private final KnowledgeBaseUploadTaskStore knowledgeBaseUploadTaskStore;
    private final KnowledgeBaseUploadAsyncService knowledgeBaseUploadAsyncService;

    @Override
    public KnowledgeBaseUploadTaskVO uploadDocument(String knowledgeBaseId, MultipartFile file) throws Exception {
        String fileName = validateUploadRequest(knowledgeBaseId, file);
        String fileType = resolveFileType(fileName);

        // 通过 knowledge_base 主键抢占，building 状态既能阻止重复上传，也能在失败后重试
        if (!knowledgeBaseStore.tryReserve(knowledgeBaseId)) {
            throw new BusinessException(
                    ResultCodeEnum.PARAM_ERROR.getCode(),
                    "knowledgeBaseId 已存在或正在构建中，请更换后重试"
            );
        }

        String taskId = UUID.randomUUID().toString().replace("-", "");
        Path tempFile = null;
        try {
            // 清理失败重试时可能残留的向量
            deleteKnowledgeBaseVectors(knowledgeBaseId);

            tempFile = saveTempFile(taskId, fileName, file);

            KnowledgeBaseUploadTaskVO task = KnowledgeBaseUploadTaskVO.builder()
                    .taskId(taskId)
                    .knowledgeBaseId(knowledgeBaseId)
                    .fileName(fileName)
                    .status("pending")
                    .message("上传任务已创建")
                    .errorMessage(null)
                    .totalChunks(0)
                    .processedChunks(0)
                    .batchSize(KnowledgeBaseUploadAsyncService.BATCH_SIZE)
                    .currentBatch(0)
                    .totalBatches(0)
                    .startTime(LocalDateTime.now())
                    .finishTime(null)
                    .build();

            knowledgeBaseUploadTaskStore.saveTask(task);

            knowledgeBaseUploadAsyncService.processUpload(
                    taskId,
                    knowledgeBaseId,
                    tempFile.toString(),
                    fileName,
                    fileType
            );

            return task;
        } catch (Exception exception) {
            if (tempFile != null) {
                Files.deleteIfExists(tempFile);
            }
            // 建任务失败时把知识库置为 failed，允许用户重试
            knowledgeBaseStore.markFailed(knowledgeBaseId);
            throw exception;
        }
    }

    @Override
    public KnowledgeBaseUploadTaskVO getUploadTask(String taskId) {
        if (!StringUtils.hasText(taskId)) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "taskId 不能为空");
        }

        KnowledgeBaseUploadTaskVO task = knowledgeBaseUploadTaskStore.getTask(taskId);
        if (task == null) {
            throw new BusinessException(ResultCodeEnum.NOT_FOUND.getCode(), "上传任务不存在: " + taskId);
        }

        return task;
    }

    @Override
    public void deleteKnowledgeBase(String knowledgeBaseId) {
        if (!StringUtils.hasText(knowledgeBaseId)) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "knowledgeBaseId 不能为空");
        }

        String status = knowledgeBaseStore.getStatus(knowledgeBaseId);
        if (KnowledgeBaseStatusEnum.BUILDING.getValue().equals(status)) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "知识库正在构建中，暂不能删除");
        }

        // 先删向量，再删知识库记录；kb_upload_task / 向量表通过外键级联清理
        deleteKnowledgeBaseVectors(knowledgeBaseId);

        if (!knowledgeBaseStore.removeKnowledgeBase(knowledgeBaseId)) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "知识库正在构建中，暂不能删除");
        }
    }

    @Override
    public List<String> listKnowledgeBases() {
        return knowledgeBaseStore.listKnowledgeBases();
    }

    private void deleteKnowledgeBaseVectors(String knowledgeBaseId) {
        FilterExpressionBuilder filterExpressionBuilder = new FilterExpressionBuilder();
        vectorStore.delete(
                filterExpressionBuilder.eq(KnowledgeMetadataConstants.KNOWLEDGE_BASE_ID, knowledgeBaseId).build()
        );
    }

    private String validateUploadRequest(String knowledgeBaseId, MultipartFile file) {
        if (!StringUtils.hasText(knowledgeBaseId)) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "knowledgeBaseId 不能为空");
        }

        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "文件不能为空");
        }

        String fileName = file.getOriginalFilename();
        if (!StringUtils.hasText(fileName)) {
            throw new BusinessException(ResultCodeEnum.PARAM_ERROR.getCode(), "文件名不能为空");
        }

        return fileName;
    }

    private String resolveFileType(String fileName) {
        FileTypeEnum fileType = FileTypeEnum.resolve(fileName);
        if (fileType == null) {
            throw new BusinessException(
                    ResultCodeEnum.PARAM_ERROR.getCode(),
                    "当前仅支持 " + FileTypeEnum.getAllowedExtensions() + " 文件类型"
            );
        }
        return fileType.getTypeCode();
    }

    private Path saveTempFile(String taskId, String fileName, MultipartFile file) throws Exception {
        Path uploadDir = Path.of(".runtime", "kb-upload").toAbsolutePath().normalize();
        Files.createDirectories(uploadDir);

        String safeFileName = fileName.replaceAll("[\\\\/:*?\"<>|]", "_");
        Path tempFile = uploadDir.resolve(taskId + "-" + safeFileName);

        file.transferTo(tempFile);
        return tempFile;
    }
}
