package com.mouhin.family.tree.common.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 族谱树形节点视图对象（含配偶和子节点）
 *
 * @author Family-Tree
 * @date 2026-07-30
 */
@Getter
@Setter
public class TreeNodeVO {

    private Long id;
    private Integer version;
    private String name;
    private Integer gender;
    private String birthDate;

    /**
     * 出生阳历所属的农历年份，由后端以阳历为真值派生；birthDate 为空时为 null
     */
    private Integer lunarBirthYear;

    private String deathDate;
    private Integer generation;
    private String colorLabel;

    /**
     * 同胞排次（1=老大 2=老二 ...），null 表示未设置
     */
    private Integer birthOrder;

    /**
     * 关系ID（配偶节点时填充，用于跨分支连线去重）
     */
    private Long relationId;

    /**
     * 是否离异（配偶节点时有效，用于连线样式）
     */
    private Boolean divorced;

    /**
     * 配偶列表（"嫁入/入赘"的卫星节点，随本节点渲染）
     */
    private List<TreeNodeVO> spouses = new ArrayList<>();

    /**
     * 血亲配偶列表（如表兄妹结婚：配偶本身在族谱中有原生分支，
     * 不嵌入为卫星节点，仅保留引用，由前端绘制跨分支连线）
     */
    private List<TreeNodeVO> bloodSpouses = new ArrayList<>();

    /**
     * 离异配偶引用列表（卫星配偶已改嫁/再婚至他处：其本人已作为卫星节点
     * 挂到当前配偶名下，本节点仅保留离异引用供连线展示，不再嵌入为卫星节点）
     */
    private List<TreeNodeVO> formerSpouses = new ArrayList<>();

    /**
     * 子节点列表
     */
    private List<TreeNodeVO> children = new ArrayList<>();
}
