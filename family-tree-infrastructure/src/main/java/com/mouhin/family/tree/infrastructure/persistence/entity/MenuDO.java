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
 * 菜单数据对象
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@Setter
@TableName("menu")
public class MenuDO {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String menuKey;
    private String title;
    private String icon;
    private String groupKey;
    private String requiredCapability;
    @TableField("is_enabled")
    private Integer enabled;
    @TableField("is_locked")
    private Integer locked;
    private String disableReason;
    @TableField("family_overridable")
    private Integer familyOverridable;
    private Integer orderNo;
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
