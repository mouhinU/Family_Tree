package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.application.service.NotificationApplicationService;
import com.mouhin.family.tree.common.dto.NotificationVO;
import com.mouhin.family.tree.common.dto.PageResult;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 通知控制器会话身份单元测试。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    private static final Long USER_ID = 7L;
    private static final Long NOTIFICATION_ID = 42L;

    @Mock
    private NotificationApplicationService notificationApplicationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new NotificationController(notificationApplicationService)).build();
    }

    @Test
    void markAsReadPassesSessionUserIdToApplicationService() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, USER_ID);

        mockMvc.perform(post("/api/notification/{id}/read", NOTIFICATION_ID).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(notificationApplicationService).markAsRead(NOTIFICATION_ID, USER_ID);
    }

    /**
     * 分页参数缺省时按 {@code FamilyTreeConsts} 的常量下发：注解里的 {@code "" + 常量} 是编译期拼接，
     * 常量改名或换值后若 Spring 未真正解析成 1 / 20，此用例即红（字面量刻意写死，不用常量自证）。
     */
    @Test
    void listFallsBackToDefaultPageAndSizeWhenParamsOmitted() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, USER_ID);
        PageResult<NotificationVO> emptyPage = new PageResult<>();
        emptyPage.setRecords(List.of());
        when(notificationApplicationService.listNotifications(USER_ID, 1, 20)).thenReturn(emptyPage);

        mockMvc.perform(get("/api/notification/list").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(notificationApplicationService).listNotifications(USER_ID, 1, 20);
    }
}
