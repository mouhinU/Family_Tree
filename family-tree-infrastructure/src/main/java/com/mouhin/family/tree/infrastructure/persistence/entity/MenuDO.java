package com.mouhin.family.tree.infrastructure.persistence.entity;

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
}
