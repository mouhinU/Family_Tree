package com.mouhin.family.tree.web.controller.admin;

import com.mouhin.family.tree.application.service.RoleMenuApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.MenuVO;
import com.mouhin.family.tree.common.dto.RoleVO;
import com.mouhin.family.tree.web.security.RequireSystemAdmin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 平台角色菜单管理控制器单元测试。
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@ExtendWith(MockitoExtension.class)
class AdminMenuControllerTest {

    private static final Long ADMIN_ID = 88L;

    @Mock
    private RoleMenuApplicationService roleMenuApplicationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminMenuController(roleMenuApplicationService)).build();
    }

    @Test
    void catalogsAndRoleMenuForwardQuery() throws Exception {
        when(roleMenuApplicationService.listMenus()).thenReturn(List.of(new MenuVO()));
        when(roleMenuApplicationService.listRoles()).thenReturn(List.of(new RoleVO()));

        mockMvc.perform(get("/api/admin/menus").session(session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isArray());
        mockMvc.perform(get("/api/admin/roles").session(session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isArray());
        mockMvc.perform(get("/api/admin/role-menu").param("roleKey", "FAMILY_OWNER").session(session()))
                .andExpect(status().isOk());
        verify(roleMenuApplicationService).getRoleMenu("FAMILY_OWNER");
    }

    @Test
    void writesUsePostAndForwardOperatorIdentity() throws Exception {
        mockMvc.perform(post("/api/admin/role-menu/save").session(session())
                        .contentType("application/json")
                        .content("{\"roleKey\":\"FAMILY_OWNER\",\"menuKeys\":[\"TIMELINE\"]}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/role-menu/reset-default").session(session())
                        .contentType("application/json").content("{\"roleKey\":\"FAMILY_OWNER\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<com.mouhin.family.tree.common.dto.RoleMenuSaveDTO> saveCaptor =
                ArgumentCaptor.forClass(com.mouhin.family.tree.common.dto.RoleMenuSaveDTO.class);
        verify(roleMenuApplicationService).saveRoleMenu(saveCaptor.capture(), eq(ADMIN_ID), eq("127.0.0.1"));
        assertEquals("FAMILY_OWNER", saveCaptor.getValue().getRoleKey());
        verify(roleMenuApplicationService).resetDefault(
                org.mockito.ArgumentMatchers.argThat(dto -> "FAMILY_OWNER".equals(dto.getRoleKey())),
                eq(ADMIN_ID), eq("127.0.0.1"));
    }

    @Test
    void blankRoleIsRejectedBeforeService() throws Exception {
        mockMvc.perform(post("/api/admin/role-menu/save").session(session())
                        .contentType("application/json").content("{\"roleKey\":\" \",\"menuKeys\":[]}"))
                .andExpect(status().isBadRequest());
        verify(roleMenuApplicationService, org.mockito.Mockito.never()).saveRoleMenu(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void deleteIsNotExposedAndEveryAdminEndpointHasGuard() throws Exception {
        mockMvc.perform(delete("/api/admin/role-menu/save").session(session()))
                .andExpect(status().isMethodNotAllowed());
        for (Method method : AdminMenuController.class.getDeclaredMethods()) {
            if (java.lang.reflect.Modifier.isPublic(method.getModifiers())) {
                assertNotNull(method.getAnnotation(RequireSystemAdmin.class), method.getName());
            }
        }
    }

    private MockHttpSession session() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, ADMIN_ID);
        session.setAttribute(FamilyTreeConsts.SESSION_USERNAME, "admin");
        return session;
    }
}
