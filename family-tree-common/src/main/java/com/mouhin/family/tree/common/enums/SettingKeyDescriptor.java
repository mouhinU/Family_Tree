package com.mouhin.family.tree.common.enums;

/**
 * 配置键的值域契约：家族级与平台级设置枚举共用的取值声明形态。
 * <p>
 * 抽出该契约的原因是规范化逻辑（{@code domain.service.SettingValueNormalizer}）必须对两级配置
 * 完全同源执行——若各自按 5 个平铺入参调用，新增配置枚举时参数顺序写错无人拦截。
 * 实现方为 {@link FamilySettingKeyEnum} 与 {@link PlatformSettingKeyEnum}（getter 由 Lombok 生成）。
 *
 * @author Family-Tree
 * @date 2026-12-05
 */
public interface SettingKeyDescriptor {

    /**
     * 配置项中文名，用于错误提示
     *
     * @return 配置项名称
     */
    String getLabel();

    /**
     * 配置项值类型，决定规范化分支
     *
     * @return 值类型
     */
    SettingValueTypeEnum getValueType();

    /**
     * 数值型配置的最小值（含）
     *
     * @return 最小值，非数值型为 null
     */
    Integer getMinValue();

    /**
     * 数值型配置的最大值（含）
     *
     * @return 最大值，非数值型为 null
     */
    Integer getMaxValue();

    /**
     * 文本型配置的最大长度
     *
     * @return 最大长度，非文本型为 null
     */
    Integer getMaxLength();
}
