package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.application.service.FamilyNodeVisibilityApplicationService;
import com.mouhin.family.tree.application.service.TimelineApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.common.dto.TimelineEventVO;
import com.mouhin.family.tree.domain.entity.TimelineEvent;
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
 * 时间线控制器的取数分支测试。
 * <p>
 * 锁定 2026-12-04 台账 G14 体量项抽出的 {@code loadEvents}：按类型取数仍需按年份二次过滤，
 * 而按年份取数不得重复过滤。
 * <p>
 * {@code timelineDefaultsToPageOneAndSize50OnTheWire} 另锁 wire 缺省值：前端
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
    void getTimelineWithoutEventTypeDelegatesYearToApplicationService() {
        when(timelineApplicationService.listEventsByYear(FAMILY_ID, 2024)).thenReturn(List.of(
                event(1L, LocalDate.of(2024, 3, 1), "BIRTH", 10L)));

        PageResult<TimelineEventVO> result = controller.getTimeline(2024, null, 1, 50, session())
                .getData();

        assertEquals(1, result.getTotal());
        assertEquals("2024-03-01", result.getRecords().get(0).getDate());
        verify(timelineApplicationService, never()).listEvents(anyLong(), anyString());
    }

    @Test
    void getTimelineWithEventTypeStillAppliesYearFilterInMemory() {
        when(timelineApplicationService.listEvents(FAMILY_ID, "DEATH")).thenReturn(List.of(
                event(2L, LocalDate.of(2020, 1, 5), "DEATH", 11L),
                event(3L, LocalDate.of(2019, 6, 7), "DEATH", 12L),
                event(4L, null, "DEATH", 13L)));

        PageResult<TimelineEventVO> result = controller.getTimeline(2020, "DEATH", 1, 50, session())
                .getData();

        assertEquals(1, result.getTotal());
        assertEquals(Long.valueOf(11L), result.getRecords().get(0).getNodeId());
    }

    @Test
    void getTimelineWithEventTypeOnlyKeepsEveryYear() {
        when(timelineApplicationService.listEvents(FAMILY_ID, "BIRTH")).thenReturn(List.of(
                event(5L, LocalDate.of(2020, 1, 5), "BIRTH", 14L),
                event(6L, LocalDate.of(2019, 6, 7), "BIRTH", 15L)));

        PageResult<TimelineEventVO> result = controller.getTimeline(null, "BIRTH", 1, 50, session())
                .getData();

        assertEquals(2, result.getTotal());
        assertFalse(result.getRecords().isEmpty());
        verify(timelineApplicationService, never()).listEventsByYear(anyLong(), any());
    }

    @Test
    void timelineDefaultsToPageOneAndSize50OnTheWire() throws Exception {
        when(timelineApplicationService.listEventsByYear(FAMILY_ID, null)).thenReturn(List.of(
                event(7L, LocalDate.of(2020, 1, 5), "BIRTH", 16L)));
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

    private static TimelineEvent event(Long id, LocalDate date, String type, Long nodeId) {
        TimelineEvent event = new TimelineEvent();
        event.setId(id);
        event.setFamilyId(FAMILY_ID);
        event.setEventDate(date);
        event.setEventType(type);
        event.setNodeId(nodeId);
        return event;
    }
}
