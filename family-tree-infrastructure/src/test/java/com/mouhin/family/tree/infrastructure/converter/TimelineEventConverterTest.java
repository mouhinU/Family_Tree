package com.mouhin.family.tree.infrastructure.converter;

import com.baomidou.mybatisplus.annotation.TableField;
import com.mouhin.family.tree.domain.entity.TimelineEvent;
import com.mouhin.family.tree.infrastructure.persistence.entity.TimelineEventDO;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 时间线事件转换器单元测试：覆盖空值入参与「是否新增」列的往返映射。
 * <p>
 * 该字段原名 {@code isNew}（违反红线 #7）已改名 {@code newlyAdded}，库列仍为 {@code is_new}，
 * 故除往返断言外还须断言 {@code @TableField} 显式列名——去掉注解会让 MyBatis-Plus 按驼峰推成
 * {@code newly_added} 而静默查不到列。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
class TimelineEventConverterTest {

    @Test
    void toDomain_null_returnsNull() {
        assertNull(TimelineEventConverter.toDomain(null));
    }

    @Test
    void toDO_null_returnsNull() {
        assertNull(TimelineEventConverter.toDO(null));
    }

    @Test
    void roundTrip_preservesNewlyAddedFlag() {
        TimelineEvent entity = new TimelineEvent();
        entity.setId(9L);
        entity.setFamilyId(7L);
        entity.setSourceType("NODE");
        entity.setSourceId(40L);
        entity.setEventType("BIRTH");
        entity.setEventDate(LocalDate.of(1990, 5, 1));
        entity.setNewlyAdded(Boolean.TRUE);

        TimelineEventDO saved = TimelineEventConverter.toDO(entity);
        TimelineEvent restored = TimelineEventConverter.toDomain(saved);

        assertEquals(Boolean.TRUE, saved.getNewlyAdded());
        assertEquals(Boolean.TRUE, restored.getNewlyAdded());
        assertEquals(entity, restored);
    }

    @Test
    void toDomainList_null_returnsEmptyList() {
        assertTrue(TimelineEventConverter.toDomainList(null).isEmpty());
    }

    @Test
    void newlyAddedField_isMappedToLegacyIsNewColumn() {
        assertEquals("is_new", annotationOf("newlyAdded").value());
        assertFalse(hasField("isNew"), "改名后不得再残留 is 前缀属性（红线 #7）");
    }

    private static TableField annotationOf(String fieldName) {
        return Arrays.stream(TimelineEventDO.class.getDeclaredFields())
                .filter(field -> field.getName().equals(fieldName))
                .findFirst()
                .orElseThrow()
                .getAnnotation(TableField.class);
    }

    private static boolean hasField(String fieldName) {
        return Arrays.stream(TimelineEventDO.class.getDeclaredFields())
                .anyMatch(field -> field.getName().equals(fieldName));
    }
}
