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
 * 跨族节点链接数据对象
 *
 * @author Family-Tree
 * @date 2026-11-20
 */
@Getter
@Setter
@TableName("family_node_link")
public class FamilyNodeLinkDO {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 源家族ID（较小节点ID端所在家族）
     */
    private Long srcFamilyId;

    /**
     * 源族谱节点ID（规范化为较小节点ID）
     */
    private Long srcNodeId;

    /**
     * 目标家族ID
     */
    private Long dstFamilyId;

    /**
     * 目标族谱节点ID（规范化为较大节点ID）
     */
    private Long dstNodeId;

    /**
     * 链接类型：1血缘同人 2姻亲指认
     */
    private Integer linkType;

    /**
     * 成链来源：1账号自动 2人工指认 3候选确认
     */
    private Integer source;

    /**
     * 确认人用户ID（账号自动来源为空）
     */
    private Long confirmedBy;

    /**
     * 人工提案ID（账号自动成链为空）
     */
    private Long proposalId;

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
