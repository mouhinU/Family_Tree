package com.mouhin.family.tree.domain.gedcom;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * GEDCOM 文件解析结果（解析中间结构，可变且不按值比较，故非 D3 口径的值对象；落库经领域实体转换）
 *
 * @author Family-Tree
 * @date 2026-08-28
 */
@Getter
@Setter
public class GedcomData {

    /** 个人记录列表 */
    private List<GedcomIndividual> individuals = new ArrayList<>();

    /** 家庭记录列表 */
    private List<GedcomFamily> families = new ArrayList<>();
}
