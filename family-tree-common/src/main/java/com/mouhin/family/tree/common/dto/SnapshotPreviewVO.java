package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 快照恢复前的预览信息：只给出规模，供二次确认弹窗展示
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class SnapshotPreviewVO {

    /**
     * 快照包含的节点数
     */
    private final Integer nodeCount;

    /**
     * 快照包含的关系数
     */
    private final Integer relationCount;
}
