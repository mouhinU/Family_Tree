package com.mouhin.family.tree.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 家族论坛回复数据对象
 *
 * @author Family-Tree
 * @date 2026-08-30
 */
@Getter
@Setter
@TableName("family_forum_reply")
public class ForumReplyDO {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 主题ID
     */
    private Long topicId;

    /**
     * 家族ID
     */
    private Long familyId;

    /**
     * 回复用户ID
     */
    private Long userId;

    /**
     * 回复用户名
     */
    private String username;

    /**
     * 回复内容
     */
    private String content;

    /**
     * 创建时间
     */
    @TableField("gmt_create")
    private LocalDateTime createTime;

    /**
     * 逻辑删除标记（列 is_deleted，1 已删 0 未删）：字段名 deleted 是全局 logic-delete-field 的触发点，
     * 删除经 UPDATE 完成，见 AGENTS.md §0.3 与 V49 迁移头注释
     */
    @TableField("is_deleted")
    private Integer deleted;
}
