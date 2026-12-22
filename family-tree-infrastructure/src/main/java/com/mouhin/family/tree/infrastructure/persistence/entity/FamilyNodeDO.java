package com.mouhin.family.tree.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 族谱节点数据对象
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Getter
@Setter
@TableName("family_node")
public class FamilyNodeDO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long familyId;

    private String name;

    private Integer gender;

    private LocalDate birthDate;

    private LocalDate deathDate;

    private Integer generation;

    /**
     * 同胞排次（1=老大 2=老二 ...），null 表示未设置
     */
    private Integer birthOrder;

    private String colorLabel;

    private String avatar;

    private String remark;

    /**
     * 农历出生日期
     */
    private String lunarBirthDate;

    /**
     * 出生日期录入历法（1阳历 2阴历，null 未记录）
     */
    private Integer birthCalendar;

    /**
     * 农历去世日期
     */
    private String lunarDeathDate;

    /**
     * 去世日期录入历法（1阳历 2阴历，null 未记录）
     */
    private Integer deathCalendar;

    /**
     * 字
     */
    private String zi;

    /**
     * 号
     */
    private String hao;

    /**
     * 讳
     */
    private String hui;

    /**
     * 坟茔位置
     */
    private String graveLocation;

    /**
     * 配偶姓名（外嫁女婚配记录）
     */
    private String spouseName;

    /**
     * 婚配方家族（外嫁女婚配记录）
     */
    private String spouseOriginFamily;

    /**
     * 人物传记（富文本，服务端已白名单清洗）
     */
    private String biography;

    @Version
    private Integer version;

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
