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
 * 通知数据对象
 *
 * @author Family-Tree
 * @date 2026-08-27
 */
@Getter
@Setter
@TableName("notification")
public class NotificationDO {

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
     * 接收用户ID
     */
    private Long userId;

    /**
     * 通知标题
     */
    private String title;

    /**
     * 通知内容
     */
    private String content;

    /**
     * 通知类型
     */
    private String notificationType;

    /**
     * 关联对象ID
     */
    private Long relatedId;

    /**
     * 是否已读（属性名避开 MySQL 保留字 read，否则 select 别名 AS read 语法错误）
     */
    @TableField("is_read")
    private Boolean readFlag;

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
     * 逻辑删除标记（列 is_deleted，1 已删 0 未删）：字段名 deleted 是全局 logic-delete-field 的触发点，
     * 删除经 UPDATE 完成，见 AGENTS.md §0.3 与 V49 迁移头注释
     */
    @TableField("is_deleted")
    private Integer deleted;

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
