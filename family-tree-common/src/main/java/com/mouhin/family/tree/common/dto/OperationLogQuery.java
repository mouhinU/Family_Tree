package com.mouhin.family.tree.common.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/**
 * 平台操作日志检索条件（查询对象，承担家族 / 类型 / 关键字 / 日期区间 / 分页）
 *
 * <p>日期按整天语义解释，起止时刻的换算由应用层完成，本对象不预设默认值。</p>
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@Setter
public class OperationLogQuery {

    /**
     * 家族ID，null 表示全部家族
     */
    private Long familyId;

    /**
     * 操作类型编码，空白表示全部
     */
    private String operationType;

    /**
     * 用户名 / 操作描述前缀，空白表示不过滤
     */
    private String keyword;

    /**
     * 起始日期，格式 yyyy-MM-dd
     */
    private LocalDate startDate;

    /**
     * 截止日期，格式 yyyy-MM-dd
     */
    private LocalDate endDate;

    /**
     * 页码，从 1 开始；为空或非正数时按首页处理
     */
    private Integer page;

    /**
     * 每页大小；为空或非正数时按默认条数处理，超过上限时截断
     */
    private Integer size;
}
