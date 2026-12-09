package com.mouhin.family.tree.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 时间线事件数据对象
 *
 * @author Family-Tree
 * @date 2026-09-12
 */
@Getter
@Setter
@TableName("family_timeline")
public class TimelineEventDO {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 家族ID
     */
    private Long familyId;

    /**
     * 来源类型：NODE/RELATION/EVENT
     */
    private String sourceType;

    /**
     * 来源ID（节点ID/关系ID/活动ID）
     */
    private Long sourceId;

    /**
     * 事件类型：BIRTH/DEATH/MARRIAGE/ACTIVITY
     */
    private String eventType;

    /**
     * 事件日期
     */
    private LocalDate eventDate;

    /**
     * 事件描述
     */
    private String description;

    /**
     * 关联节点ID（出生/去世时填写）
     */
    private Long nodeId;

    /**
     * 关联关系ID（结婚时填写）
     */
    private Long relationId;

    /**
     * 是否新增数据：1新增 0修改（POJO 属性按红线 #7 不带 `is` 前缀，列名显式映射）
     */
    @TableField("is_new")
    private Boolean newlyAdded;

    /**
     * 创建时间
     */
    @TableField("gmt_create")
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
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
