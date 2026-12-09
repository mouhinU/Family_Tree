package com.mouhin.family.tree.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 家族快照数据对象
 *
 * @author Family-Tree
 * @date 2026-08-28
 */
@Getter
@Setter
@TableName("family_snapshot")
public class FamilySnapshotDO {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 家族ID
     */
    private Long familyId;

    /**
     * 快照名称
     */
    private String snapshotName;

    /**
     * 快照描述
     */
    private String description;

    /**
     * 创建人ID
     */
    private Long creatorId;

    /**
     * 创建人姓名
     */
    private String creatorName;

    /**
     * 节点数量
     */
    private Integer nodeCount;

    /**
     * 关系数量
     */
    private Integer relationCount;

    /**
     * 快照数据(JSON格式,包含所有节点和关系)
     */
    private String snapshotData;

    /**
     * 创建时间
     */
    @TableField("gmt_create")
    private LocalDateTime createTime;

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
