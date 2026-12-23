package com.mouhin.family.tree.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 族谱关系数据对象
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Getter
@Setter
@TableName("family_relation")
public class FamilyRelationDO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long familyId;

    /**
     * 关系起点节点（亲子关系中为父节点，夫妻关系中为男方）
     */
    private Long fromNodeId;

    /**
     * 关系终点节点（亲子关系中为子节点，夫妻关系中为女方）
     */
    private Long toNodeId;

    /**
     * 关系类型：1-亲子 2-夫妻
     */
    private Integer relationType;

    private LocalDate marriageDate;

    /**
     * 结婚日期录入历法：1阳历 2阴历，NULL 表示未记录（按阳历回显）
     */
    private Integer marriageCalendar;

    private LocalDate divorceDate;

    /**
     * 离异日期录入历法：1阳历 2阴历，NULL 表示未记录（按阳历回显）
     */
    private Integer divorceCalendar;

    /**
     * 是否离异（独立于离异日期，日期可为空）
     */
    @TableField("is_divorced")
    private Boolean divorced;

    /**
     * 是否丧偶（配偶一方去世，独立于离异状态）
     */
    @TableField("is_widowed")
    private Boolean widowed;

    /**
     * 婚姻次序（第几任配偶）
     */
    private Integer marriageOrder;

    /**
     * 婚姻终止方式：DIVORCED / WIDOWED / ALIVE
     */
    private String endType;

    @Version
    private Integer version;

    @TableField("gmt_create")
    private LocalDateTime createTime;

    @TableField("gmt_modified")
    private LocalDateTime updateTime;

    /**
     * 审计列 creator（V48 补列）：插入时由 AuditFieldMetaObjectHandler 写入当前登录账号 ID，
     * 无登录态时写 sys（带 fill 的列无条件进 INSERT，留 null 即违反 NOT NULL，见 ADR-008）
     */
    @TableField(value = "creator", fill = FieldFill.INSERT)
    private String creator;

    /**
     * 审计列 modifier（V48 补列）：更新即刷新为操作业务的用户 ID；无登录态时保留实体旧值、
     * 旧值缺失才写 sys，故语义是"最后一次由登录用户触发的写"（见 AGENTS.md C4 与 ADR-008）
     */
    @TableField(value = "modifier", fill = FieldFill.INSERT_UPDATE)
    private String modifier;
}
