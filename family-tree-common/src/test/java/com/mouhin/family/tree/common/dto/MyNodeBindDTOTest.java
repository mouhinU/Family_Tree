package com.mouhin.family.tree.common.dto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 本人节点标记请求对象单元测试：覆盖赋值读取与"空值表示取消标记"的契约。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
class MyNodeBindDTOTest {

    @Test
    void nodeIdRoundTrips() {
        MyNodeBindDTO dto = new MyNodeBindDTO();
        dto.setNodeId(400L);

        assertEquals(400L, dto.getNodeId());
    }

    @Test
    void nullNodeIdMeansUnbind() {
        MyNodeBindDTO dto = new MyNodeBindDTO();
        dto.setNodeId(400L);
        dto.setNodeId(null);

        assertNull(dto.getNodeId());
    }
}
