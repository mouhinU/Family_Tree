package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 快照创建结果
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class SnapshotCreateVO {

    /**
     * 新建快照ID
     */
    private final Long snapshotId;

    /**
     * 快照创建时间
     */
    private final LocalDateTime createTime;
}
