package com.mouhin.family.tree.domain.entity;

import java.time.LocalDateTime;

/**
 * 操作日志检索条件值对象（不可变，无标识、按值比较；分页游标不在此列，由端口方法单独传入）
 *
 * @param familyId      家族ID，null 表示全部家族
 * @param operationType 操作类型编码，null 表示全部
 * @param keyword       用户名 / 操作描述前缀，null 表示不过滤
 * @param startTime     操作时间下界（含），null 表示不限
 * @param endTime       操作时间上界（含），null 表示不限
 * @author Family-Tree
 * @date 2026-12-04
 */
public record OperationLogFilter(Long familyId,
                                 String operationType,
                                 String keyword,
                                 LocalDateTime startTime,
                                 LocalDateTime endTime) {
}
