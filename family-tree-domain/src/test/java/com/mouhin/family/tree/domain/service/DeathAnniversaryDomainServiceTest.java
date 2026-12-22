package com.mouhin.family.tree.domain.service;

import com.mouhin.family.tree.common.enums.BirthCalendarEnum;
import com.mouhin.family.tree.common.util.LunarSolarUtil;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 忌日提醒领域服务单元测试。
 * 覆盖：窗口命中与排序、录入历法缺失时按阳历重复、阴历录入按农历月日逐年反算。
 *
 * @author Family-Tree
 * @date 2026-12-22
 */
class DeathAnniversaryDomainServiceTest {

    private DeathAnniversaryDomainService domainService;

    @BeforeEach
    void setUp() {
        domainService = new DeathAnniversaryDomainService();
    }

    @Test
    void calculateUpcoming_sortedByAnniversaryDateAndWithinWindow() {
        FamilyNode near = node(1L, "近", LocalDate.now().minusYears(9), BirthCalendarEnum.SOLAR.getCode());
        FamilyNode far = node(2L, "远", LocalDate.now().plusDays(6).minusYears(20), null);

        List<DeathAnniversaryDomainService.AnniversaryInfo> result =
                domainService.calculateUpcoming(List.of(far, near), 7);

        assertEquals(2, result.size());
        assertEquals(1L, result.get(0).getNodeId());
        assertEquals(2L, result.get(1).getNodeId());
        assertTrue(result.get(0).getAnniversaryDate().isBefore(result.get(1).getAnniversaryDate())
                || result.get(0).getAnniversaryDate().isEqual(result.get(1).getAnniversaryDate()));
        assertEquals(ChronoUnit.DAYS.between(LocalDate.now(), result.get(0).getAnniversaryDate()),
                result.get(0).getDaysUntil());
    }

    @Test
    void calculateUpcoming_withoutCalendarRecorded_repeatsBySolarMonthDay() {
        FamilyNode legacy = node(1L, "未记录", LocalDate.of(1986, 9, 18), null);

        List<DeathAnniversaryDomainService.AnniversaryInfo> result =
                domainService.calculateUpcoming(List.of(legacy), 400);

        assertEquals(1, result.size());
        assertFalse(result.get(0).isLunarBased());
        assertEquals(9, result.get(0).getAnniversaryDate().getMonthValue());
        assertEquals(18, result.get(0).getAnniversaryDate().getDayOfMonth());
    }

    /**
     * 阴历录入的忌日按农历月日反算：落点农历串与登记串同月同日，且带出农历展示串
     */
    @Test
    void calculateUpcoming_lunarEntryRepeatsByLunarMonthDay() {
        FamilyNode lunar = node(1L, "阴历忌", LocalDate.of(1986, 9, 18), BirthCalendarEnum.LUNAR.getCode());

        List<DeathAnniversaryDomainService.AnniversaryInfo> result =
                domainService.calculateUpcoming(List.of(lunar), 400);

        assertEquals(1, result.size());
        DeathAnniversaryDomainService.AnniversaryInfo info = result.get(0);
        assertTrue(info.isLunarBased());
        assertEquals("丙寅年八月十五", info.getLunarDeathDate());
        LunarSolarUtil.LunarParts base = LunarSolarUtil.solarToLunarParts(info.getDeathDate());
        LunarSolarUtil.LunarParts next = LunarSolarUtil.solarToLunarParts(info.getAnniversaryDate());
        assertEquals(base.month(), next.month());
        assertEquals(base.day(), next.day());
        assertEquals(base.leap(), next.leap());
    }

    @Test
    void calculateUpcoming_nullDeathDateExcluded() {
        assertTrue(domainService.calculateUpcoming(List.of(node(1L, "在世", null, 2)), 7).isEmpty());
    }

    private FamilyNode node(Long id, String name, LocalDate deathDate, Integer deathCalendar) {
        FamilyNode node = new FamilyNode();
        node.setId(id);
        node.setName(name);
        node.setDeathDate(deathDate);
        node.setDeathCalendar(deathCalendar);
        return node;
    }
}
