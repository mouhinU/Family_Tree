package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.TimelineEventVO;
import com.mouhin.family.tree.domain.entity.TimelineEvent;
import com.mouhin.family.tree.domain.repository.FamilyEventRepository;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import com.mouhin.family.tree.domain.repository.TimelineEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 时间线取数入口 {@code listEventVOs} 的分支与字段映射测试。
 * <p>
 * 2026-12-08 随台账 G11 残余收口，{@code TimelineEvent → TimelineEventVO} 的转换与
 * "类型 / 年份" 组合取数分支从 {@code web.controller.user.TimelineController} 下沉到本服务，
 * 锁定分支的用例随之从 {@code TimelineControllerTest} 迁到此处。
 *
 * @author Family-Tree
 * @date 2026-12-08
 */
@ExtendWith(MockitoExtension.class)
class TimelineApplicationServiceTest {

    private static final Long FAMILY_ID = 5L;

    @Mock
    private TimelineEventRepository timelineEventRepository;

    @Mock
    private FamilyNodeRepository familyNodeRepository;

    @Mock
    private FamilyRelationRepository familyRelationRepository;

    @Mock
    private FamilyEventRepository familyEventRepository;

    private TimelineApplicationService timelineApplicationService;

    @BeforeEach
    void setUp() {
        timelineApplicationService = new TimelineApplicationService(timelineEventRepository,
                familyNodeRepository, familyRelationRepository, familyEventRepository);
    }

    @Test
    void listEventVOsWithoutTypeReadsThroughTheYearEntryPoint() {
        when(timelineEventRepository.listByFamilyId(FAMILY_ID)).thenReturn(List.of(
                event(1L, "BIRTH", LocalDate.parse("2024-03-01"), 10L, null)));

        List<TimelineEventVO> result = timelineApplicationService.listEventVOs(FAMILY_ID, 2024, null);

        assertEquals(1, result.size());
        assertEquals("2024-03-01", result.get(0).getDate());
        verify(timelineEventRepository, never()).listByFamilyIdAndEventType(anyLong(), anyString());
    }

    /**
     * 时间线按农历全序倒序：仓库返回的乱序行被重排，缺日期行沉底，且每行带出农历串
     */
    @Test
    void listEventVOs_sortedByLunarMonthDayDescending() {
        when(timelineEventRepository.listByFamilyId(FAMILY_ID)).thenReturn(List.of(
                event(1L, "BIRTH", LocalDate.parse("2024-01-05"), 10L, null),
                event(2L, "DEATH", LocalDate.parse("2024-06-18"), 11L, null),
                event(3L, "MARRIAGE", LocalDate.parse("2024-03-01"), 12L, null),
                event(4L, "ACTIVITY", null, null, null)));

        List<TimelineEventVO> result = timelineApplicationService.listEventVOs(FAMILY_ID, null, null);

        assertEquals(List.of(2L, 3L, 1L, 4L), result.stream().map(TimelineEventVO::getId).toList());
        assertEquals("甲辰年五月十三", result.get(0).getLunarDate());
        assertEquals("", result.get(3).getDate());
        assertNull(result.get(3).getLunarDate());
    }

    /**
     * 同农历月日的跨年事件按阳历日期定序，闰月排在本体月之后
     */
    @Test
    void listEventVOs_sameLunarMonthDayOrdersBySolarDate() {
        when(timelineEventRepository.listByFamilyIdAndEventType(FAMILY_ID, "BIRTH")).thenReturn(List.of(
                event(1L, "BIRTH", LocalDate.parse("2017-06-25"), 10L, null),
                event(2L, "BIRTH", LocalDate.parse("2017-07-23"), 11L, null)));

        List<TimelineEventVO> result = timelineApplicationService.listEventVOs(FAMILY_ID, 2017, "BIRTH");

        assertEquals(List.of(2L, 1L), result.stream().map(TimelineEventVO::getId).toList());
        assertTrue(result.get(0).getLunarDate().startsWith("丁酉年闰六月"));
    }

    @Test
    void listEventVOsWithBlankTypeAlsoReadsThroughTheYearEntryPoint() {
        when(timelineEventRepository.listByFamilyId(FAMILY_ID)).thenReturn(List.of());

        List<TimelineEventVO> result = timelineApplicationService.listEventVOs(FAMILY_ID, null, "   ");

        assertTrue(result.isEmpty());
        verify(timelineEventRepository).listByFamilyId(FAMILY_ID);
        verify(timelineEventRepository, never()).listByFamilyIdAndEventType(anyLong(), anyString());
    }

    @Test
    void listEventVOsWithTypeAndYearFiltersTheTypedResultAgain() {
        when(timelineEventRepository.listByFamilyIdAndEventType(FAMILY_ID, "DEATH")).thenReturn(List.of(
                event(2L, "DEATH", LocalDate.parse("2020-01-05"), 11L, null),
                event(3L, "DEATH", LocalDate.parse("2019-06-07"), 12L, null),
                event(4L, "DEATH", null, 13L, null)));

        List<TimelineEventVO> result = timelineApplicationService.listEventVOs(FAMILY_ID, 2020, "DEATH");

        assertEquals(1, result.size());
        assertEquals(Long.valueOf(2L), result.get(0).getId());
        verify(timelineEventRepository, never()).listByFamilyId(any());
    }

    @Test
    void listEventVOsWithoutYearKeepsEveryTypedRecord() {
        when(timelineEventRepository.listByFamilyIdAndEventType(FAMILY_ID, "BIRTH")).thenReturn(List.of(
                event(5L, "BIRTH", LocalDate.parse("2020-01-05"), 14L, null),
                event(6L, "BIRTH", LocalDate.parse("2019-06-07"), 15L, null)));

        List<TimelineEventVO> result = timelineApplicationService.listEventVOs(FAMILY_ID, null, "BIRTH");

        assertEquals(2, result.size());
    }

    @Test
    void listEventVOsMapsEveryVoFieldFromTheEntity() {
        when(timelineEventRepository.listByFamilyIdAndEventType(FAMILY_ID, "MARRIAGE")).thenReturn(List.of(
                event(7L, "MARRIAGE", LocalDate.parse("2021-10-01"), null, 90L)));

        TimelineEventVO vo = timelineApplicationService.listEventVOs(FAMILY_ID, 2021, "MARRIAGE")
                .get(0);

        assertEquals("2021-10-01", vo.getDate());
        assertEquals("MARRIAGE", vo.getType());
        assertEquals("描述", vo.getDescription());
        assertEquals(Long.valueOf(90L), vo.getRelationId());
        assertTrue(vo.getNewlyAdded());
        assertEquals(Long.valueOf(7L), vo.getId());
    }

    @Test
    void listEventVOsMapsMissingDateToEmptyString() {
        when(timelineEventRepository.listByFamilyId(FAMILY_ID)).thenReturn(List.of(
                event(8L, "ACTIVITY", null, 16L, null)));

        TimelineEventVO vo = timelineApplicationService.listEventVOs(FAMILY_ID, null, null).get(0);

        assertEquals("", vo.getDate());
        assertEquals(Long.valueOf(16L), vo.getNodeId());
    }

    private static TimelineEvent event(Long id, String type, LocalDate date, Long nodeId, Long relationId) {
        TimelineEvent event = new TimelineEvent();
        event.setId(id);
        event.setFamilyId(FAMILY_ID);
        event.setEventType(type);
        event.setEventDate(date);
        event.setDescription("描述");
        event.setNodeId(nodeId);
        event.setRelationId(relationId);
        event.setNewlyAdded(id % 2 != 0);
        return event;
    }
}
