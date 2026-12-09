package com.mouhin.family.tree.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 角色字典数据对象
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@Setter
@TableName("role")
public class RoleDO {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String roleKey;
    private String roleName;
    private String scopeType;
    private Integer roleWeight;
    private String remark;
    @TableField("gmt_create")
    private LocalDateTime createTime;
    @TableField("gmt_modified")
    private LocalDateTime updateTime;
}
