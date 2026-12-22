package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.application.service.FamilyNodeVisibilityApplicationService;
import com.mouhin.family.tree.application.service.TimelineApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.common.dto.TimelineEventVO;
import com.mouhin.family.tree.common.util.LunarSolarUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 时间线控制器的取数入口与分页测试。
 * <p>
 * 2026-12-08 把 {@code TimelineEvent → TimelineEventVO} 的转换与 {@code eventType} / {@code year}
 * 组合取数分支下沉到 {@link TimelineApplicationService#listEventVOs}（web 不再 import 领域实体，
 * 台账 G11 残余收口），三条分支锁定的用例随之迁到 {@code TimelineApplicationServiceTest}。
 * 本类只锁控制器侧仍持有的两件事：<b>单点取数</b>（只经 {@code listEventVOs}，不再回退到取实体的旧端口）
 * 与 <b>wire 缺省分页值</b>。
 * <p>
 * {@code timelineDefaultsToPageOneAndSize50OnTheWire} 锁 wire 缺省值：前端
 * {@code static/js/ft/modal-tools.js} 以 {@code FT.api('/api/timeline')} 无参调用，
 * 页大小完全由服务端 {@code @RequestParam(defaultValue = ...)} 决定，
 * 该值曾随台账红线 #2 的常量上收被误替换为全局 {@code DEFAULT_PAGE_SIZE}（50 → 20，事件凭空少 30 条）。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@ExtendWith(MockitoExtension.class)
class TimelineControllerTest {

    private static final Long FAMILY_ID = 5L;
    private static final Long USER_ID = 7L;

    @Mock
    private TimelineApplicationService timelineApplicationService;

    @Mock
    private FamilyNodeVisibilityApplicationService visibilityService;

    private TimelineController controller;

    @BeforeEach
    void setUp() {
        controller = new TimelineController(timelineApplicationService, visibilityService);
        when(visibilityService.resolveDetailVisibleNodeIds(FAMILY_ID, USER_ID)).thenReturn(null);
        when(visibilityService.resolveVisibleRelationIds(FAMILY_ID, null)).thenReturn(null);
    }

    @Test
    void getTimelineFetchesThroughTheVoEntryPointOnly() {
        when(timelineApplicationService.listEventVOs(FAMILY_ID, 2024, null))
                .thenReturn(List.of(event(1L, "2024-03-01", "BIRTH", 10L)));

        PageResult<TimelineEventVO> result = controller.getTimeline(2024, null, 1, 50, session())
                .getData();

        assertEquals(1, result.getTotal());
        assertEquals("2024-03-01", result.getRecords().get(0).getDate());
        verify(timelineApplicationService, never()).listEvents(anyLong(), anyString());
        verify(timelineApplicationService, never()).listEventsByYear(anyLong(), any());
    }

    @Test
    void getTimelinePassesYearAndTypeThroughUntouched() {
        when(timelineApplicationService.listEventVOs(FAMILY_ID, 2020, "DEATH"))
                .thenReturn(List.of(event(2L, "2020-01-05", "DEATH", 11L)));

        PageResult<TimelineEventVO> result = controller.getTimeline(2020, "DEATH", 1, 50, session())
                .getData();

        assertEquals(1, result.getTotal());
        assertEquals(Long.valueOf(11L), result.getRecords().get(0).getNodeId());
    }

    @Test
    void getTimelineKeepsEveryRecordWhenNoFilterGiven() {
        when(timelineApplicationService.listEventVOs(FAMILY_ID, null, "BIRTH")).thenReturn(List.of(
                event(5L, "2020-01-05", "BIRTH", 14L),
                event(6L, "2019-06-07", "BIRTH", 15L)));

        PageResult<TimelineEventVO> result = controller.getTimeline(null, "BIRTH", 1, 50, session())
                .getData();

        assertEquals(2, result.getTotal());
        assertFalse(result.getRecords().isEmpty());
    }

    @Test
    void timelineDefaultsToPageOneAndSize50OnTheWire() throws Exception {
        when(timelineApplicationService.listEventVOs(FAMILY_ID, null, null))
                .thenReturn(List.of(event(7L, LocalDate.now().toString(), "BIRTH", 16L)));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

        mockMvc.perform(get("/api/timeline").session(session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(50))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    private MockHttpSession session() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_FAMILY_ID, FAMILY_ID);
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, USER_ID);
        return session;
    }

    private static TimelineEventVO event(Long id, String date, String type, Long nodeId) {
        return new TimelineEventVO(date, type, "描述", nodeId, null, false, id,
                LunarSolarUtil.solarTextToLunarOrNull(date));
    }
}
