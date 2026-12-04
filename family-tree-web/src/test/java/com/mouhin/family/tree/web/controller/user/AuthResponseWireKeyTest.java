package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.common.dto.CurrentUserVO;
import com.mouhin.family.tree.common.dto.LoginSessionVO;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 登录态响应 wire 键名回归测试。
 *
 * <p>登录与会话资料接口把 {@code Map} 换成具名 VO 后，平台管理员标志靠
 * {@code @JsonProperty("isSystemAdmin")} 保留原键名（POJO 属性按红线 #7 不带 {@code is} 前缀）。
 * 该键是平台管理入口的唯一判据（static/js/ft/admin.js 读取 {@code res.data.isSystemAdmin}），
 * 注解若失效只会静默改变键名，故在此断言序列化结果而非 getter。</p>
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
class AuthResponseWireKeyTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void loginSessionKeepsSystemAdminWireKey() {
        LoginSessionVO vo = new LoginSessionVO(7L, "小明", "token-1", false, false, true, null, null, null);
        JsonNode node = jsonMapper.readTree(jsonMapper.writeValueAsString(vo));

        assertTrue(node.path("isSystemAdmin").asBoolean());
        assertFalse(node.has("systemAdmin"));
        assertFalse(node.path("hasFamily").asBoolean());
        assertEquals("token-1", node.path("csrfToken").asString());
        assertTrue(node.path("familyId").isNull());
    }

    @Test
    void currentUserKeepsSystemAdminWireKey() {
        CurrentUserVO vo = new CurrentUserVO(7L, "小明", 1, "1990-01-01", "一九九〇腊月初一", 1,
                "a@b.c", "13800000000", 88L, "token-2", false, true, true,
                9L, "蒙氏", "OWNER", "INVITE", true, false);
        JsonNode node = jsonMapper.readTree(jsonMapper.writeValueAsString(vo));

        assertTrue(node.path("isSystemAdmin").asBoolean());
        assertFalse(node.has("systemAdmin"));
        assertFalse(node.path("gedcomImportEnabled").asBoolean());
        assertEquals(88L, node.path("nodeId").asLong());
    }
}
