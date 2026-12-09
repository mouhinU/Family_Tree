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
 * 祭奠记录数据对象
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Getter
@Setter
@TableName("family_offering")
public class FamilyOfferingDO {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 上香/烧纸的用户ID
     */
    private Long userId;

    /**
     * 所属家族ID
     */
    private Long familyId;

    /**
     * 受祭的已故节点ID
     */
    private Long nodeId;

    /**
     * 祭奠类型：1-香烛 2-烧纸
     */
    private Integer offeringType;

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
