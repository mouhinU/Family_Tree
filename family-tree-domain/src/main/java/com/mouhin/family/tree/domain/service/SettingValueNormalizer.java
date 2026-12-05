package com.mouhin.family.tree.domain.service;

import com.mouhin.family.tree.common.enums.SettingKeyDescriptor;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.FamilySetting;

/**
 * 配置取值规范化器：家族级与平台级配置共用同一套按值类型的校验规则。
 * <p>
 * 抽出共性的原因是"平台管理页能写进去的值"必须与"业务判定读到的值"完全一致，
 * 两处各自实现会随配置项增多而漂移。
 *
 * @author Family-Tree
 * @date 2026-11-16
 */
final class SettingValueNormalizer {

    /**
     * 布尔配置允许的取值
     */
    private static final String TRUE_TEXT = "true";

    /**
     * 布尔配置允许的取值
     */
    private static final String FALSE_TEXT = "false";

    private SettingValueNormalizer() {
    }

    /**
     * 按配置键声明的值类型规范化并校验取值。
     *
     * <p>入参取 {@link SettingKeyDescriptor} 而非五个平铺值域参数：两级配置必须同源规范化，
     * 平铺入参在新增配置枚举时可能把顺序写错且无人拦截（红线 #4 亦判 6 参违规）。
     *
     * @param key 配置键的值域契约（家族级 / 平台级枚举均实现）
     * @param raw 原始取值
     * @return 规范化后的取值
     */
    static String normalize(SettingKeyDescriptor key, String raw) {
        String label = key.getLabel();
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            throw new BusinessException("配置项「" + label + "」不能为空");
        }
        return switch (key.getValueType()) {
            case BOOLEAN -> normalizeBoolean(label, value);
            case INTEGER -> normalizeInteger(key, value);
            case STRING -> normalizeString(label, key.getMaxLength(), value);
        };
    }

    private static String normalizeBoolean(String label, String value) {
        String lowered = value.toLowerCase();
        if (!TRUE_TEXT.equals(lowered) && !FALSE_TEXT.equals(lowered)) {
            throw new BusinessException("配置项「" + label + "」仅接受 true 或 false");
        }
        return lowered;
    }

    private static String normalizeInteger(SettingKeyDescriptor key, String value) {
        String label = key.getLabel();
        Integer minValue = key.getMinValue();
        Integer maxValue = key.getMaxValue();
        int parsed;
        try {
            parsed = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new BusinessException("配置项「" + label + "」必须是整数");
        }
        if (minValue != null && parsed < minValue) {
            throw new BusinessException("配置项「" + label + "」须在 " + minValue + " 至 " + maxValue + " 之间");
        }
        if (maxValue != null && parsed > maxValue) {
            throw new BusinessException("配置项「" + label + "」须在 " + minValue + " 至 " + maxValue + " 之间");
        }
        return String.valueOf(parsed);
    }

    private static String normalizeString(String label, Integer maxLength, String value) {
        int limit = maxLength == null ? FamilySetting.MAX_VALUE_LENGTH : maxLength;
        if (value.length() > limit) {
            throw new BusinessException("配置项「" + label + "」长度不能超过" + limit);
        }
        return value;
    }
}
