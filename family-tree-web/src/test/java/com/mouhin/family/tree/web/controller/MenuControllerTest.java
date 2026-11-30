package com.mouhin.family.tree.web.controller;

import com.mouhin.family.tree.application.service.MenuApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.MenuVO;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.web.config.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 当前用户菜单控制器单元测试。
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@ExtendWith(MockitoExtension.class)
class MenuControllerTest {

    private static final Long USER_ID = 7L;

    @Mock
    private MenuApplicationService menuApplicationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new MenuController(menuApplicationService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void currentMenusUseSessionIdentityAndDisableCaching() throws Exception {
        MenuVO menu = new MenuVO();
        menu.setMenuKey("TIMELINE");
        menu.setTitle("时间线");
        menu.setOrderNo(10);
        when(menuApplicationService.listCurrentMenus(USER_ID)).thenReturn(List.of(menu));

        mockMvc.perform(get("/api/menu/current").session(session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].menuKey").value("TIMELINE"))
                .andExpect(header().string("Cache-Control", "no-store, private"))
                .andExpect(header().doesNotExist("Pragma"))
                .andExpect(header().doesNotExist("Expires"));
        verify(menuApplicationService).listCurrentMenus(USER_ID);
    }

    @Test
    void unauthenticatedRequestIsDelegatedToBusinessException() throws Exception {
        when(menuApplicationService.listCurrentMenus(null)).thenThrow(new BusinessException("请先登录"));

        mockMvc.perform(get("/api/menu/current"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请先登录"));
        verify(menuApplicationService).listCurrentMenus(null);
    }

    private MockHttpSession session() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, USER_ID);
        return session;
    }
}
