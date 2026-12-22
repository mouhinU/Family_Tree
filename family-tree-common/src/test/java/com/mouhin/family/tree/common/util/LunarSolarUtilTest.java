package com.mouhin.family.tree.common.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 农历↔阳历换算工具单元测试。
 * 覆盖：阳历转农历、宽松解析、农历转阳历（含闰月）、边界与非法输入。
 *
 * @author Family-Tree
 * @date 2026-11-14
 */
class LunarSolarUtilTest {

    @Test
    void solarToLunarProducesGanzhiYearMonthDay() {
        assertEquals("丙寅年四月二十", LunarSolarUtil.solarToLunar(LocalDate.of(1986, 5, 28)));
        assertEquals("己亥年腊月十一", LunarSolarUtil.solarToLunar(LocalDate.of(2020, 1, 5)));
    }

    @Test
    void solarToLunarReturnsNullForNull() {
        assertNull(LunarSolarUtil.solarToLunar(null));
    }

    @Test
    void solarTextToLunarParsesAndFormats() {
        assertEquals("丙寅年四月二十", LunarSolarUtil.solarTextToLunar("1986-05-28"));
        assertEquals("丙寅年四月二十", LunarSolarUtil.solarTextToLunar("  1986-05-28  "));
    }

    @Test
    void solarTextToLunarReturnsNullForBlank() {
        assertNull(LunarSolarUtil.solarTextToLunar(null));
        assertNull(LunarSolarUtil.solarTextToLunar(""));
        assertNull(LunarSolarUtil.solarTextToLunar("   "));
    }

    @Test
    void solarTextToLunarThrowsOnMalformed() {
        assertThrows(RuntimeException.class, () -> LunarSolarUtil.solarTextToLunar("不是日期"));
    }

    @Test
    void solarTextToLunarOrNullSwallowsMalformed() {
        assertNull(LunarSolarUtil.solarTextToLunarOrNull("不是日期"));
        assertNull(LunarSolarUtil.solarTextToLunarOrNull("2020-13-45"));
        assertEquals("丙寅年四月二十", LunarSolarUtil.solarTextToLunarOrNull("1986-05-28"));
    }

    @Test
    void solarToLunarYearKeepsSolarYearAfterSpringFestival() {
        assertEquals(1986, LunarSolarUtil.solarToLunarYear(LocalDate.of(1986, 5, 28)));
        assertEquals(1990, LunarSolarUtil.solarToLunarYear(LocalDate.of(1990, 11, 23)));
    }

    @Test
    void solarToLunarYearFallsBackToPreviousYearBeforeSpringFestival() {
        // 1991 年春节为 1991-02-15，1 月出生仍属庚午（1990）年
        assertEquals(1990, LunarSolarUtil.solarToLunarYear(LocalDate.of(1991, 1, 8)));
        // 仅有年份的占位日期 YYYY-01-01 一律落在上一个农历年
        assertEquals(1949, LunarSolarUtil.solarToLunarYear(LocalDate.of(1950, 1, 1)));
    }

    @Test
    void solarToLunarYearReturnsNullForNull() {
        assertNull(LunarSolarUtil.solarToLunarYear(null));
    }

    @Test
    void lunarToSolarHandlesNormalMonth() {
        assertEquals(LocalDate.of(1986, 5, 28), LunarSolarUtil.lunarToSolar(1986, 4, 20, false));
    }

    @Test
    void lunarToSolarHandlesLeapMonth() {
        // 2017 年闰六月初一 → 阳历 2017-07-23
        assertEquals(LocalDate.of(2017, 7, 23), LunarSolarUtil.lunarToSolar(2017, 6, 1, true));
        // 同月非闰六月初一 → 阳历 2017-06-24
        assertEquals(LocalDate.of(2017, 6, 24), LunarSolarUtil.lunarToSolar(2017, 6, 1, false));
    }

    /**
     * 阴历口径逐年反算：1986-09-18（丙寅年八月十五）的下一个八月十五在 1987-10-07，
     * 而阳历同月同日会落在 1987-09-18——两种口径相差 19 天，正是本批修掉的错位。
     */
    @Test
    void nextOccurrenceLunarRepeatsTheLunarMonthDayNotTheSolarOne() {
        LocalDate base = LocalDate.of(1986, 9, 18);
        LocalDate from = LocalDate.of(1987, 1, 1);

        assertEquals(LocalDate.of(1987, 10, 7), LunarSolarUtil.nextOccurrence(base, from, true));
        assertEquals(LocalDate.of(1987, 9, 18), LunarSolarUtil.nextOccurrence(base, from, false));
        assertEquals("丁卯年八月十五", LunarSolarUtil.solarToLunar(
                LunarSolarUtil.nextOccurrence(base, from, true)));
    }

    /**
     * 阳历口径遇到平年 2 月 29 日退到 2 月 28 日，而不是整年跳过
     */
    @Test
    void nextOccurrenceSolarKeepsLeapDayInPlainYears() {
        assertEquals(LocalDate.of(2021, 2, 28), LunarSolarUtil.nextOccurrence(
                LocalDate.of(2020, 2, 29), LocalDate.of(2021, 1, 1), false));
    }

    @Test
    void nextOccurrenceReturnsNullWhenEitherArgumentMissing() {
        assertNull(LunarSolarUtil.nextOccurrence(null, LocalDate.of(2026, 1, 1), true));
        assertNull(LunarSolarUtil.nextOccurrence(LocalDate.of(2026, 1, 1), null, false));
    }

    /**
     * 目标农历月无该日（腊月三十→廿九）与目标年无该闰月（闰六月→六月）两处回退
     */
    @Test
    void lunarToSolarPartsFallsBackForMissingDayAndMissingLeapMonth() {
        LunarSolarUtil.LunarParts laThirty =
                LunarSolarUtil.solarToLunarParts(LocalDate.of(2024, 2, 9));
        assertEquals(30, laThirty.day());
        assertEquals(LocalDate.of(2025, 1, 28), LunarSolarUtil.lunarToSolar(laThirty, 2024));

        LunarSolarUtil.LunarParts leapJune =
                LunarSolarUtil.solarToLunarParts(LocalDate.of(2017, 7, 23));
        assertTrue(leapJune.leap());
        assertEquals(LocalDate.of(2026, 7, 14), LunarSolarUtil.lunarToSolar(leapJune, 2026));
    }

    @Test
    void parseLunarMonthDayAcceptsGanzhiLeapAndNumericForms() {
        assertEquals(new LunarSolarUtil.LunarMonthDay(8, 15, false),
                LunarSolarUtil.parseLunarMonthDay("丙寅年八月十五"));
        assertEquals(new LunarSolarUtil.LunarMonthDay(6, 1, true),
                LunarSolarUtil.parseLunarMonthDay("丁酉年闰六月初一"));
        assertEquals(new LunarSolarUtil.LunarMonthDay(8, 15, false),
                LunarSolarUtil.parseLunarMonthDay("1986-8-15"));
    }

    @Test
    void parseLunarMonthDayRejectsUnsupportedWritings() {
        assertNull(LunarSolarUtil.parseLunarMonthDay(null));
        assertNull(LunarSolarUtil.parseLunarMonthDay("  "));
        assertNull(LunarSolarUtil.parseLunarMonthDay("8月15日"));
        assertNull(LunarSolarUtil.parseLunarMonthDay("初八"));
        assertNull(LunarSolarUtil.parseLunarMonthDay("丙寅年十三月初一"));
    }

    /**
     * 农历月日比较：同月号下闰月排在本体月之后
     */
    @Test
    void compareByLunarMonthDayOrdersLeapMonthAfterItsOwnMonth() {
        LocalDate own = LocalDate.of(2017, 6, 25);
        LocalDate leap = LocalDate.of(2017, 7, 23);
        assertTrue(LunarSolarUtil.compareByLunarMonthDay(own, leap) < 0);
        assertTrue(LunarSolarUtil.compareByLunarMonthDay(leap, own) > 0);
        assertEquals(0, LunarSolarUtil.compareByLunarMonthDay(leap, leap));
        assertTrue(LunarSolarUtil.compareByLunarMonthDay(null, own) > 0);
    }

    @Test
    void roundTripSolarLunarSolarIsStable() {
        LocalDate solar = LocalDate.of(2023, 3, 18);
        com.nlf.calendar.Lunar lunar = com.nlf.calendar.Solar.fromYmd(
                solar.getYear(), solar.getMonthValue(), solar.getDayOfMonth()).getLunar();
        LocalDate back = LunarSolarUtil.lunarToSolar(
                lunar.getYear(), Math.abs(lunar.getMonth()), lunar.getDay(), lunar.getMonth() < 0);
        assertEquals(solar, back);
        assertEquals(LunarSolarUtil.solarToLunar(solar), LunarSolarUtil.solarToLunar(back));
    }
}
