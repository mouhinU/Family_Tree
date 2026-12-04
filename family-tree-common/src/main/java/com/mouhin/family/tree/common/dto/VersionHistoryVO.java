package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 版本历史记录条目（节点与关系历史共用同一字段集，响应侧只读）
 *
 * <p>操作人IP与归属ID属于内部审计字段，不下发到版本时间线。</p>
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class VersionHistoryVO {

    /**
     * 操作类型：CREATE / UPDATE / DELETE / ROLLBACK
     */
    private final String operationType;

    /**
     * 版本号，作为回滚目标使用
     */
    private final Integer versionNumber;

    /**
     * 变更摘要
     */
    private final String changeSummary;

    /**
     * 操作人姓名
     */
    private final String operatorName;

    /**
     * 记录时间
     */
    private final LocalDateTime createTime;

    /**
     * 变更前镜像JSON，创建记录为 null
     */
    private final String beforeData;

    /**
     * 变更后镜像JSON，删除记录为 null
     */
    private final String afterData;
}
