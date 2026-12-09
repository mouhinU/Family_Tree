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
 * 关系修改历史数据对象
 *
 * @author Family-Tree
 * @date 2026-08-28
 */
@Getter
@Setter
@TableName("family_relation_history")
public class RelationHistoryDO {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 关系ID
     */
    private Long relationId;

    /**
     * 家族ID
     */
    private Long familyId;

    /**
     * 操作类型: CREATE/UPDATE/DELETE
     */
    private String operationType;

    /**
     * 操作人ID
     */
    private Long operatorId;

    /**
     * 操作人姓名
     */
    private String operatorName;

    /**
     * 修改前的数据(JSON格式)
     */
    private String beforeData;

    /**
     * 修改后的数据(JSON格式)
     */
    private String afterData;

    /**
     * 变更摘要
     */
    private String changeSummary;

    /**
     * 操作IP地址
     */
    private String ipAddress;

    /**
     * 操作时间
     */
    @TableField("gmt_create")
    private LocalDateTime createTime;

    /**
     * 版本号(从1开始递增)
     */
    private Integer versionNumber;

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
