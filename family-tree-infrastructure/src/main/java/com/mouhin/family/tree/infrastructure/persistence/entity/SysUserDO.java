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
 * 系统用户数据对象（V39 起表名由 sys_user 更名为 account）
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Getter
@Setter
@TableName("account")
public class SysUserDO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String passwordHash;

    private String nickname;

    /**
     * 邮箱（选填，非空时全局唯一，可用于登录）
     */
    private String email;

    /**
     * 手机号（选填，非空时全局唯一，可用于登录）
     */
    private String phone;

    /**
     * 性别（0未知 1男 2女，与 family_node.gender 同口径）
     */
    private Integer gender;

    /**
     * 出生日期
     */
    private String birthDate;

    /**
     * 农历出生日期（由阳历推导，个人信息记录两个日期）
     */
    private String lunarBirthDate;

    /**
     * 出生日期录入历法（1阳历 2阴历，null 未记录）
     */
    private Integer birthCalendar;

    /**
     * 当前激活的家族ID（多家族管理）
     */
    private Long currentFamilyId;

    /**
     * 是否族谱节点自动开通的账号（区别于真人注册账号，删除节点时据此回收）
     */
    @TableField("is_auto_account")
    private Boolean autoAccount;

    /**
     * 是否需要在下次登录时强制修改密码（一次性初始口令场景为 true）
     */
    @TableField("must_change_password")
    private Boolean mustChangePassword;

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
