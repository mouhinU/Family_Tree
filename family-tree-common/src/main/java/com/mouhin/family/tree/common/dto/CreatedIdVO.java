package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 以 {@code id} 为唯一返回字段的创建结果，供活动、纪念日、论坛主题三个端点共用
 * （三者 wire 字段同名，各建一个单字段类属重复契约）。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class CreatedIdVO {

    /**
     * 新建记录ID
     */
    private final Long id;
}
