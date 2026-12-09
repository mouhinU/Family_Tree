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
 * 跨族节点链接提案数据对象
 *
 * @author Family-Tree
 * @date 2026-11-28
 */
@Getter
@Setter
@TableName("family_node_link_proposal")
public class FamilyNodeLinkProposalDO {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long srcFamilyId;
    private Long srcNodeId;
    private Long dstFamilyId;
    private Long dstNodeId;
    private Integer linkType;
    private String status;
    private Integer srcRequirement;
    private Integer dstRequirement;
    private Long activeSrcNodeId;
    private Long activeDstNodeId;
    private Long initiatorId;
    private Long initiatorFamilyId;
    private String reason;
    private String reviewComment;
    private Long reviewedBy;
    private LocalDateTime reviewedAt;
    private LocalDateTime expireAt;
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
