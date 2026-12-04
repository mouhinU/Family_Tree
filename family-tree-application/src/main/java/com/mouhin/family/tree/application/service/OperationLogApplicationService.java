package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.OperationLogDTO;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.domain.entity.OperationLog;
import com.mouhin.family.tree.domain.repository.OperationLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 操作日志应用服务
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Service
public class OperationLogApplicationService {

    private static final Logger logger = LoggerFactory.getLogger(OperationLogApplicationService.class);

    /**
     * 分页单页条数上限（C4：拼接进 LIMIT 的 size 必须受上限常量约束）
     */
    private static final int MAX_PAGE_SIZE = 100;

    private final OperationLogRepository operationLogRepository;

    public OperationLogApplicationService(OperationLogRepository operationLogRepository) {
        this.operationLogRepository = operationLogRepository;
    }

    /**
     * 一条操作日志的写入参数（值对象）：8 个平铺字段封装为命令对象，避免入口方法超出行参红线
     *
     * @param userId        操作用户ID
     * @param username      操作用户名
     * @param operationType 操作类型
     * @param operationDesc 操作描述
     * @param targetType    操作对象类型
     * @param targetId      操作对象ID
     * @param familyId      家族ID
     * @param ipAddress     客户端IP
     */
    public record OperationLogCmd(Long userId, String username, String operationType, String operationDesc,
                                  String targetType, Long targetId, Long familyId, String ipAddress) {
    }

    /**
     * 记录操作日志。
     * 日志记录失败不应影响主业务流程，因此内部捕获异常并记录错误日志。
     *
     * @param cmd 日志写入命令
     */
    public void log(OperationLogCmd cmd) {
        try {
            OperationLog logEntry = new OperationLog();
            logEntry.setUserId(cmd.userId());
            logEntry.setUsername(cmd.username());
            logEntry.setOperationType(cmd.operationType());
            logEntry.setOperationDesc(cmd.operationDesc());
            logEntry.setTargetType(cmd.targetType());
            logEntry.setTargetId(cmd.targetId());
            logEntry.setFamilyId(cmd.familyId());
            logEntry.setIpAddress(cmd.ipAddress());
            logEntry.setCreateTime(LocalDateTime.now());
            operationLogRepository.save(logEntry);
        } catch (Exception e) {
            // 日志记录失败不应影响主业务流程
            logger.error("Failed to write operation log: type={} user={} desc={}",
                    cmd.operationType(), cmd.username(), cmd.operationDesc(), e);
        }
    }

    /**
     * 分页查询操作日志
     *
     * @param familyId      家族ID
     * @param operationType 操作类型过滤（可选）
     * @param page          页码（从1开始，小于1按1处理）
     * @param size          每页大小（夹到 1~{@value #MAX_PAGE_SIZE}）
     * @return 分页结果
     */
    public PageResult<OperationLogDTO> listLogs(Long familyId, String operationType,
                                                int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String trimmedType = (operationType != null && !operationType.isBlank())
                ? operationType.trim() : null;

        long total = operationLogRepository.countByFamilyId(familyId, trimmedType);

        if (total == 0) {
            return new PageResult<>(List.of(), 0L, safePage, safeSize);
        }

        int offset = (safePage - 1) * safeSize;
        List<OperationLog> records = operationLogRepository.findByFamilyId(
                familyId, trimmedType, offset, safeSize);

        List<OperationLogDTO> dtoList = records.stream().map(this::toDTO).collect(Collectors.toList());

        return new PageResult<>(dtoList, total, safePage, safeSize);
    }

    private OperationLogDTO toDTO(OperationLog logEntry) {
        OperationLogDTO dto = new OperationLogDTO();
        dto.setId(logEntry.getId());
        dto.setUserId(logEntry.getUserId());
        dto.setUsername(logEntry.getUsername());
        dto.setOperationType(logEntry.getOperationType());
        dto.setOperationDesc(logEntry.getOperationDesc());
        dto.setTargetType(logEntry.getTargetType());
        dto.setTargetId(logEntry.getTargetId());
        dto.setIpAddress(logEntry.getIpAddress());
        dto.setCreateTime(logEntry.getCreateTime());
        return dto;
    }
}
