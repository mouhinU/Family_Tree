package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 快照条目（列表与详情共用，不含快照正文JSON）
 *
 * <p>快照正文是整族节点与关系的序列化数据，仅用于恢复流程，不下发到列表接口。</p>
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class SnapshotVO {

    /**
     * 快照ID
     */
    private final Long id;

    /**
     * 快照名称
     */
    private final String snapshotName;

    /**
     * 快照描述
     */
    private final String description;

    /**
     * 快照包含的节点数
     */
    private final Integer nodeCount;

    /**
     * 快照包含的关系数
     */
    private final Integer relationCount;

    /**
     * 创建人姓名
     */
    private final String creatorName;

    /**
     * 快照创建时间
     */
    private final LocalDateTime createTime;
}
