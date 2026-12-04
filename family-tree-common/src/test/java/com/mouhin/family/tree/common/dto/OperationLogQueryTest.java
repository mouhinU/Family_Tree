package com.mouhin.family.tree.common.dto;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 平台日志检索查询对象单元测试：覆盖字段读写与"未填即不过滤"的契约。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
class OperationLogQueryTest {

    @Test
    void freshQueryCarriesNoDefaults() {
        OperationLogQuery query = new OperationLogQuery();

        assertNull(query.getFamilyId());
        assertNull(query.getOperationType());
        assertNull(query.getKeyword());
        assertNull(query.getStartDate());
        assertNull(query.getEndDate());
        assertNull(query.getPage());
        assertNull(query.getSize());
    }

    @Test
    void allConditionsRoundTrip() {
        OperationLogQuery query = new OperationLogQuery();
        query.setFamilyId(100L);
        query.setOperationType("NODE_CREATE");
        query.setKeyword("meng");
        query.setStartDate(LocalDate.of(2026, 12, 1));
        query.setEndDate(LocalDate.of(2026, 12, 4));
        query.setPage(3);
        query.setSize(50);

        assertEquals(100L, query.getFamilyId());
        assertEquals("NODE_CREATE", query.getOperationType());
        assertEquals("meng", query.getKeyword());
        assertEquals(LocalDate.of(2026, 12, 1), query.getStartDate());
        assertEquals(LocalDate.of(2026, 12, 4), query.getEndDate());
        assertEquals(3, query.getPage());
        assertEquals(50, query.getSize());
    }
}
