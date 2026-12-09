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
 * 家族数据对象
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Getter
@Setter
@TableName("family")
public class FamilyDO {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 家族名称
     */
    private String name;

    /**
     * 邀请码（唯一随机码）
     */
    private String inviteCode;

    /**
     * 创建者（族长）用户ID
     */
    private Long creatorId;

    /**
     * 堂号
     */
    private String hallName;

    /**
     * 籍贯
     */
    private String ancestralHome;

    /**
     * 辈分管理列数
     */
    private Integer generationCols;

    /**
     * 辈分管理行数
     */
    private Integer generationRows;

    /**
     * 家族状态：NORMAL / FROZEN / ARCHIVED
     */
    private String status;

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
