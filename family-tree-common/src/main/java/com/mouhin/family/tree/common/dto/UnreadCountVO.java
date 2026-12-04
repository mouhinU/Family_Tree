package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 未读私信总数
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class UnreadCountVO {

    /**
     * 未读消息条数
     */
    private final Long count;
}
