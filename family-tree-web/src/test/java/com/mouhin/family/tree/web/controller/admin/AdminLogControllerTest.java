package com.mouhin.family.tree.web.controller.admin;

import com.mouhin.family.tree.application.service.PlatformAdminApplicationService;
import com.mouhin.family.tree.common.dto.OperationLogQuery;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.web.config.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 平台日志检索控制器单元测试：锁定查询对象绑定与既有请求参数契约。
 *
 * <p>日期字段无 {@code @DateTimeFormat}（契约模块不依赖 Spring），此处证明
 * ISO 的 {@code yyyy-MM-dd} 仍能绑定为 {@link LocalDate}，前端无需改动。</p>
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@ExtendWith(MockitoExtension.class)
class AdminLogControllerTest {

    private static final Long FAMILY_ID = 100L;
    private static final String OPERATION_TYPE = "NODE_CREATE";
    private static final String KEYWORD = "meng";

    @Mock
    private PlatformAdminApplicationService platformAdminService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminLogController(platformAdminService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void queryParamsBindIntoSingleQueryObject() throws Exception {
        when(platformAdminService.listOperationLogs(any()))
                .thenReturn(new PageResult<>(List.of(), 0L, 3, 50));

        mockMvc.perform(get("/api/admin/logs")
                        .param("familyId", String.valueOf(FAMILY_ID))
                        .param("operationType", OPERATION_TYPE)
                        .param("keyword", "  " + KEYWORD + "  ")
                        .param("startDate", "2026-12-01")
                        .param("endDate", "2026-12-04")
                        .param("page", "3")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        OperationLogQuery query = captureQuery();
        assertEquals(FAMILY_ID, query.getFamilyId());
        assertEquals(OPERATION_TYPE, query.getOperationType());
        assertEquals(KEYWORD, query.getKeyword());
        assertEquals(LocalDate.of(2026, 12, 1), query.getStartDate());
        assertEquals(LocalDate.of(2026, 12, 4), query.getEndDate());
        assertEquals(3, query.getPage().intValue());
        assertEquals(50, query.getSize().intValue());
    }

    @Test
    void absentParamsLeaveQueryFieldsNullForServiceDefaults() throws Exception {
        when(platformAdminService.listOperationLogs(any()))
                .thenReturn(new PageResult<>(List.of(), 0L, 1, 20));

        mockMvc.perform(get("/api/admin/logs")).andExpect(status().isOk());

        OperationLogQuery query = captureQuery();
        assertNull(query.getFamilyId());
        assertNull(query.getOperationType());
        assertNull(query.getKeyword());
        assertNull(query.getStartDate());
        assertNull(query.getEndDate());
        assertNull(query.getPage());
        assertNull(query.getSize());
    }

    @Test
    void oversizedKeywordRejectedBeforeReachingService() throws Exception {
        mockMvc.perform(get("/api/admin/logs").param("keyword", "字".repeat(51)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("搜索关键词不能超过50个字符"));

        verify(platformAdminService, never()).listOperationLogs(any());
    }

    private OperationLogQuery captureQuery() {
        ArgumentCaptor<OperationLogQuery> captor = ArgumentCaptor.forClass(OperationLogQuery.class);
        verify(platformAdminService).listOperationLogs(captor.capture());
        return captor.getValue();
    }
}
