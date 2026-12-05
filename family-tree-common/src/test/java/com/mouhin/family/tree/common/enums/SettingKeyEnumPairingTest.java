package com.mouhin.family.tree.common.enums;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 平台 / 家族配置键白名单单元测试：锁定两层键域的同名配对、按编码查找的失败关闭，以及清单完整性与取值形态自洽。
 *
 * <p>同名配对是三级生效链（家族覆盖 → 平台覆盖 → 代码默认）的前提：家族键在平台层缺同名项时，
 * 平台默认层会静默少一项，家族未覆盖时该键直接回落到代码默认，平台管理员看不出改动未生效。</p>
 *
 * @author Family-Tree
 * @date 2026-12-05
 */
class SettingKeyEnumPairingTest {

    /**
     * 数值型配置的取值形态：值类型与区间 / 长度字段须一一对应
     */
    private record ValueShape(String code, String defaultValue, SettingValueTypeEnum valueType,
                              Integer minValue, Integer maxValue, Integer maxLength) {
    }

    @Test
    void familyKeysPairExactlyWithSameCodePlatformKeys() {
        for (FamilySettingKeyEnum familyKey : FamilySettingKeyEnum.values()) {
            Optional<PlatformSettingKeyEnum> platformKey = PlatformSettingKeyEnum.findByCode(familyKey.getCode());

            assertTrue(platformKey.isPresent(), "家族键缺少同名平台键：" + familyKey.getCode());
            assertEquals(Optional.of(familyKey), platformKey.get().matchingFamilyKey());
        }

        long pairedCount = Arrays.stream(PlatformSettingKeyEnum.values())
                .filter(PlatformSettingKeyEnum::isFamilyScoped)
                .count();

        assertEquals(FamilySettingKeyEnum.values().length, pairedCount);
    }

    @Test
    void findByCodeTrimsAndFailsClosedAcrossKeyDomains() {
        assertEquals(Optional.of(PlatformSettingKeyEnum.MAX_NODE_COUNT),
                PlatformSettingKeyEnum.findByCode("  MAX_NODE_COUNT  "));
        assertEquals(Optional.of(FamilySettingKeyEnum.DATA_EXPORT_ENABLED),
                FamilySettingKeyEnum.findByCode("DATA_EXPORT_ENABLED"));

        assertTrue(PlatformSettingKeyEnum.findByCode(null).isEmpty());
        assertTrue(PlatformSettingKeyEnum.findByCode("   ").isEmpty());
        assertTrue(PlatformSettingKeyEnum.findByCode("NO_SUCH_KEY").isEmpty());
        assertTrue(FamilySettingKeyEnum.findByCode("NO_SUCH_KEY").isEmpty());
        assertFalse(PlatformSettingKeyEnum.REGISTER_ENABLED.isFamilyScoped());
        assertTrue(PlatformSettingKeyEnum.REGISTER_ENABLED.matchingFamilyKey().isEmpty());
        assertTrue(FamilySettingKeyEnum.findByCode(PlatformSettingKeyEnum.MAX_FAMILY_COUNT.getCode()).isEmpty());
    }

    @Test
    void listAllReturnsEveryKeyInDeclarationOrderAsFreshCopy() {
        assertEquals(Arrays.asList(PlatformSettingKeyEnum.values()), PlatformSettingKeyEnum.listAll());
        assertEquals(Arrays.asList(FamilySettingKeyEnum.values()), FamilySettingKeyEnum.listAll());

        List<PlatformSettingKeyEnum> platformKeys = PlatformSettingKeyEnum.listAll();
        platformKeys.clear();

        assertEquals(PlatformSettingKeyEnum.values().length, PlatformSettingKeyEnum.listAll().size());
    }

    @Test
    void everyKeyCarriesRenderableMetadataAndCoherentValueShape() {
        List<ValueShape> shapes = new ArrayList<>(PlatformSettingKeyEnum.values().length
                + FamilySettingKeyEnum.values().length);
        for (PlatformSettingKeyEnum key : PlatformSettingKeyEnum.listAll()) {
            assertEquals(key.name(), key.getCode());
            assertFalse(key.getLabel().isBlank(), "配置键缺少中文名：" + key.getCode());
            assertFalse(key.getDescription().isBlank(), "配置键缺少用途说明：" + key.getCode());
            shapes.add(new ValueShape(key.getCode(), key.getDefaultValue(), key.getValueType(),
                    key.getMinValue(), key.getMaxValue(), key.getMaxLength()));
        }
        for (FamilySettingKeyEnum key : FamilySettingKeyEnum.listAll()) {
            assertEquals(key.name(), key.getCode());
            assertFalse(key.getLabel().isBlank(), "配置键缺少中文名：" + key.getCode());
            assertFalse(key.getDescription().isBlank(), "配置键缺少用途说明：" + key.getCode());
            shapes.add(new ValueShape(key.getCode(), key.getDefaultValue(), key.getValueType(),
                    key.getMinValue(), key.getMaxValue(), key.getMaxLength()));
        }

        shapes.forEach(this::assertValueShape);
    }

    /**
     * 按值类型断言区间 / 长度字段形态。语句式 {@code switch} 按红线 #10 带 {@code default}，
     * 该分支在新增 {@link SettingValueTypeEnum} 常量而未补校验时会显式失败，而非静默放过。
     *
     * @param shape 待校验的配置键取值形态
     */
    private void assertValueShape(ValueShape shape) {
        assertFalse(shape.defaultValue().isBlank(), "配置键缺少默认值：" + shape.code());
        switch (shape.valueType()) {
            case BOOLEAN -> {
                assertTrue("true".equals(shape.defaultValue()) || "false".equals(shape.defaultValue()),
                        "布尔配置默认值须为 true / false：" + shape.code());
                assertNull(shape.minValue(), "布尔配置不应声明最小值：" + shape.code());
                assertNull(shape.maxValue(), "布尔配置不应声明最大值：" + shape.code());
                assertNull(shape.maxLength(), "布尔配置不应声明长度上限：" + shape.code());
            }
            case INTEGER -> {
                assertNotNull(shape.minValue(), "数值配置缺少最小值：" + shape.code());
                assertNotNull(shape.maxValue(), "数值配置缺少最大值：" + shape.code());
                assertTrue(shape.minValue() <= shape.maxValue(), "数值配置区间倒挂：" + shape.code());
                int defaultValue = Integer.parseInt(shape.defaultValue());
                assertTrue(defaultValue >= shape.minValue() && defaultValue <= shape.maxValue(),
                        "默认值落在区间之外：" + shape.code());
                assertNull(shape.maxLength(), "数值配置不应声明长度上限：" + shape.code());
            }
            case STRING -> {
                assertNotNull(shape.maxLength(), "文本配置缺少长度上限：" + shape.code());
                assertNull(shape.minValue(), "文本配置不应声明最小值：" + shape.code());
                assertNull(shape.maxValue(), "文本配置不应声明最大值：" + shape.code());
            }
            default -> throw new IllegalStateException("未覆盖的配置值类型形态：" + shape.valueType());
        }
    }
}
