package com.mouhin.family.tree.common.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 族谱节点数据传输对象
 *
 * <p>同时承担「节点详情响应」与「更新请求体」两个角色。作为更新请求时按**部分更新**口径使用
 * （排次、逝世日期等入口只提交变动字段），因此姓名不强制非空——空白姓名由应用层忽略、保留原值；
 * 创建请求的姓名必填校验由 {@link NodeCreateDTO} 承担。</p>
 *
 * @author Family-Tree
 * @date 2026-07-30
 */
@Getter
@Setter
public class FamilyNodeDTO {

    private Long id;

    private Integer version;

    @Size(max = 50, message = "姓名长度不能超过50个字符")
    private String name;
    private Integer gender;
    private String birthDate;
    private String deathDate;
    private Integer generation;
    private Integer birthOrder;
    private String colorLabel;
    private String avatar;
    private String remark;

    /**
     * 农历出生日期
     */
    private String lunarBirthDate;

    /**
     * 出生日期录入历法（1阳历 2阴历，见 BirthCalendarEnum；随出生日期提交）
     */
    private Integer birthCalendar;

    /**
     * 农历去世日期
     */
    private String lunarDeathDate;

    /**
     * 去世日期录入历法（1阳历 2阴历，缺省按阳历重复忌日）
     */
    private Integer deathCalendar;

    /**
     * 字
     */
    @Size(max = 50, message = "字长度不能超过50个字符")
    private String zi;

    /**
     * 号
     */
    @Size(max = 50, message = "号长度不能超过50个字符")
    private String hao;

    /**
     * 讳
     */
    @Size(max = 50, message = "讳长度不能超过50个字符")
    private String hui;

    /**
     * 坟茔位置
     */
    @Size(max = 200, message = "坟茔位置长度不能超过200个字符")
    private String graveLocation;

    /**
     * 配偶姓名（外嫁女婚配记录）
     */
    @Size(max = 50, message = "配偶姓名长度不能超过50个字符")
    private String spouseName;

    /**
     * 婚配方家族（外嫁女婚配记录）
     */
    @Size(max = 100, message = "婚配方家族长度不能超过100个字符")
    private String spouseOriginFamily;
}
