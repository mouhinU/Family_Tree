package com.mouhin.family.tree.domain.entity;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 族谱树节点（领域视图对象）：建树算法的输出，表达一个节点在树上的位置与挂载形态。
 * <p>
 * 与持久化实体 {@link FamilyNode} 区分：本对象承载血亲配偶识别、卫星配偶挂载、改嫁/续弦
 * 优先级等建树业务规则的结论，不写回数据库。展示层契约由应用层转换生成，字段与本类一一对应。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@Setter
public class FamilyTreeNode {

    /**
     * 节点ID
     */
    private Long id;

    /**
     * 乐观锁版本号
     */
    private Integer version;

    /**
     * 姓名
     */
    private String name;

    /**
     * 性别：1=男，2=女，0=未知
     */
    private Integer gender;

    /**
     * 出生日期文本（YYYY-MM-DD），未记录时为 null
     */
    private String birthDate;

    /**
     * 出生阳历所属的农历年份，由阳历为真值派生；birthDate 为空时为 null
     */
    private Integer lunarBirthYear;

    /**
     * 逝世日期文本（YYYY-MM-DD），未记录时为 null
     */
    private String deathDate;

    /**
     * 辈分序号
     */
    private Integer generation;

    /**
     * 颜色标注
     */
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
     * 是否离异（配偶节点时有效）
     */
    private Boolean divorced;

    /**
     * 配偶列表（"嫁入/入赘"的卫星节点，随本节点渲染）
     */
    private List<FamilyTreeNode> spouses = new ArrayList<>();

    /**
     * 血亲配偶列表（配偶本身在族谱中有原生分支，仅保留引用供跨分支连线）
     */
    private List<FamilyTreeNode> bloodSpouses = new ArrayList<>();

    /**
     * 离异配偶引用列表（本人已作为卫星节点挂到他处，本节点仅保留离异引用）
     */
    private List<FamilyTreeNode> formerSpouses = new ArrayList<>();

    /**
     * 子节点列表
     */
    private List<FamilyTreeNode> children = new ArrayList<>();
}
