package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/**
 * 版本历史的分页响应（保持既有前端契约的 list / total / page / size 四个键）
 *
 * <p>与 {@link PageResult} 的区别：本页型沿用历史接口既有的 list 键名，
 * 供版本时间线在不改动前端的前提下替换裸 Map 返回。</p>
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class VersionHistoryPageVO<T> {

    /**
     * 当前页记录
     */
    private final List<T> list;

    /**
     * 符合条件的记录总数
     */
    private final long total;

    /**
     * 请求页码（原样回显，越界值由应用层在查询时收敛）
     */
    private final int page;

    /**
     * 请求每页大小（原样回显）
     */
    private final int size;
}
