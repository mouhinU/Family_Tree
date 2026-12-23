package com.mouhin.family.tree.domain.entity;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 族人详情（领域视图对象）：详情场景所需的节点字段与全部配偶关系分组结论。
 * <p>
 * 分组规则（血亲配偶 / 在婚 / 离异前配偶）属领域知识，故由建树领域服务产出；
 * 展示层契约由应用层转换生成，字段与本类及其内嵌 {@link SpouseRelation} 一一对应。
 * 可见性收口在上层完成，仅对有权查看的节点调用。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@Setter
public class FamilyNodeDetail {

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
     * 出生日期文本（YYYY-MM-DD）
     */
    private String birthDate;

    /**
     * 逝世日期文本（YYYY-MM-DD）
     */
    private String deathDate;

    /**
     * 辈分序号
     */
    private Integer generation;

    /**
     * 同胞排次（1=老大 ...），null 表示未设置
     */
    private Integer birthOrder;

    /**
     * 颜色标注
     */
    private String colorLabel;

    /**
     * 备注
     */
    private String remark;

    /**
     * 农历生日
     */
    private String lunarBirthDate;

    /**
     * 出生日期录入历法（1阳历 2阴历，null 未记录）
     */
    private Integer birthCalendar;

    /**
     * 农历逝世日
     */
    private String lunarDeathDate;

    /**
     * 去世日期录入历法（1阳历 2阴历，null 按阳历重复）
     */
    private Integer deathCalendar;

    /**
     * 字
     */
    private String zi;

    /**
     * 号
     */
    private String hao;

    /**
     * 辈字（讳）
     */
    private String hui;

    /**
     * 墓地位置
     */
    private String graveLocation;

    /**
     * 配偶姓名（节点上直记的配偶，未建档时使用）
     */
    private String spouseName;

    /**
     * 配偶出身家族
     */
    private String spouseOriginFamily;

    /**
     * 在婚/续弦配偶（非血亲、未离异）
     */
    private List<SpouseRelation> spouses = new ArrayList<>();

    /**
     * 血亲配偶（本身在族谱中有原生分支）
     */
    private List<SpouseRelation> bloodSpouses = new ArrayList<>();

    /**
     * 离异/丧偶前配偶
     */
    private List<SpouseRelation> formerSpouses = new ArrayList<>();

    /**
     * 单条配偶关系明细（领域视图对象）
     *
     * @author Family-Tree
     * @date 2026-12-04
     */
    @Getter
    @Setter
    public static class SpouseRelation {

        /**
         * 配偶节点ID
         */
        private Long nodeId;

        /**
         * 配偶姓名
         */
        private String name;

        /**
         * 关系ID（用于婚姻设置管理）
         */
        private Long relationId;

        /**
         * 关系乐观锁版本号
         */
        private Integer version;

        /**
         * 是否离异
         */
        private Boolean divorced;

        /**
         * 是否丧偶
         */
        private Boolean widowed;

        /**
         * 结婚日期文本（YYYY-MM-DD）
         */
        private String marriageDate;

        /**
         * 结婚日期录入历法（1阳历 2阴历，NULL 未记录）
         */
        private Integer marriageCalendar;

        /**
         * 离异日期文本（YYYY-MM-DD）
         */
        private String divorceDate;

        /**
         * 离异日期录入历法（1阳历 2阴历，NULL 未记录）
         */
        private Integer divorceCalendar;

        /**
         * 血亲亲缘标签（血亲配偶时填充）
         */
        private String bloodRelationLabel;
    }
}
