package com.mouhin.family.tree.common.util;

import com.nlf.calendar.Lunar;
import com.nlf.calendar.LunarMonth;
import com.nlf.calendar.Solar;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;

/**
 * 农历（阴历）↔阳历（公历）换算工具。
 * <p>
 * 基于 6tail lunar（与前端 lunar-javascript 同作者、同版本换算表），保证前端实时预览
 * 与后端落库结果完全一致。出生日期以阳历为唯一真值，农历一律由阳历推导，故 AI 导入、
 * GEDCOM 导入及任何仅提交阳历的入口都能自动补齐农历；篡改农历字符串会被后端以阳历重算纠正。
 * <p>
 * 按农历重复的纪念日必须逐年到当年农历月日重新反算阳历：农历月日在阳历上逐年漂移
 * （实测 1986 年八月十五为 09-18，1987 年同期为 10-07，相差 19 天），直接复用阳历同月同日会连年错位。
 *
 * @author Family-Tree
 * @date 2026-11-14
 */
public final class LunarSolarUtil {

    /** 农历月名（下标 = 月份 - 1），与 lunar 库 getMonthInChinese 用词一致 */
    private static final String[] LUNAR_MONTH_NAMES = {
            "正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊"};

    /** 农历日名（下标 = 日 - 1），含"初一…初十/十一…二十/廿一…三十" */
    private static final String[] LUNAR_DAY_NAMES = {
            "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
            "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
            "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"};

    private LunarSolarUtil() {
    }

    /**
     * 农历日期三元组与展示串：month 取 1–12，闰月由 leap 标记，不在 month 上取负值。
     *
     * @param year 农历年（以正月为岁首，可能与阳历年相差 1）
     * @param month 农历月（1–12）
     * @param day 农历日（1–30）
     * @param leap 是否闰月
     * @param text 展示串，如"丙寅年八月十五"
     */
    public record LunarParts(int year, int month, int day, boolean leap, String text) {
    }

    /**
     * 仅含月日的农历口径，用于判定手填农历串能否参与逐年重复计算。
     *
     * @param month 农历月（1–12）
     * @param day 农历日（1–30）
     * @param leap 是否闰月
     */
    public record LunarMonthDay(int month, int day, boolean leap) {
    }

    /**
     * 阳历日期转农历字符串（含干支纪年）。
     *
     * @param solarDate 阳历日期，可为 null
     * @return 形如"丙寅年四月廿一"的农历字符串；solarDate 为 null 时返回 null
     */
    public static String solarToLunar(LocalDate solarDate) {
        if (solarDate == null) {
            return null;
        }
        return textOf(solarDate.getYear(), solarDate.getMonthValue(), solarDate.getDayOfMonth());
    }

    /**
     * 阳历日期转农历三元组（含闰月标记与展示串）。
     *
     * @param solarDate 阳历日期，可为 null
     * @return 农历三元组；solarDate 为 null 时返回 null
     */
    public static LunarParts solarToLunarParts(LocalDate solarDate) {
        if (solarDate == null) {
            return null;
        }
        Lunar lunar = lunarOf(solarDate);
        return new LunarParts(lunar.getYear(), Math.abs(lunar.getMonth()), lunar.getDay(),
                lunar.getMonth() < 0, textOf(lunar));
    }

    /**
     * 阳历日期字符串（yyyy-MM-dd）转农历字符串。
     *
     * @param solarDateText 阳历日期字符串，可为 null 或空白
     * @return 农历字符串；入参为空时返回 null
     */
    public static String solarTextToLunar(String solarDateText) {
        if (solarDateText == null || solarDateText.isBlank()) {
            return null;
        }
        return solarToLunar(LocalDate.parse(solarDateText.trim()));
    }

    /**
     * 宽松版阳历字符串转农历：空白或非法格式一律返回 null，不抛异常。
     * <p>
     * 用于 account.birth_date 这类历史上未做格式校验的自由字符串，避免个人信息保存被非法日期打断。
     *
     * @param solarDateText 阳历日期字符串
     * @return 农历字符串；空白或无法解析时返回 null
     */
    public static String solarTextToLunarOrNull(String solarDateText) {
        if (solarDateText == null || solarDateText.isBlank()) {
            return null;
        }
        try {
            return solarToLunar(LocalDate.parse(solarDateText.trim()));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 阳历日期转其所属的农历年份数字。
     * <p>
     * 农历以正月为岁首，阳历 1 月至春节前的日期仍属上一个农历年，故结果可能与阳历年相差 1。
     *
     * @param solarDate 阳历日期，可为 null
     * @return 农历年份；solarDate 为 null 时返回 null
     */
    public static Integer solarToLunarYear(LocalDate solarDate) {
        if (solarDate == null) {
            return null;
        }
        return lunarOf(solarDate).getYear();
    }

    /**
     * 农历日期转阳历日期。
     *
     * @param lunarYear  农历年
     * @param lunarMonth 农历月（1–12）
     * @param lunarDay   农历日（1–30）
     * @param isLeap     是否闰月
     * @return 对应阳历日期
     */
    public static LocalDate lunarToSolar(int lunarYear, int lunarMonth, int lunarDay, boolean isLeap) {
        int month = isLeap ? -lunarMonth : lunarMonth;
        Solar solar = Lunar.fromYmd(lunarYear, month, lunarDay).getSolar();
        return LocalDate.of(solar.getYear(), solar.getMonth(), solar.getDay());
    }

    /**
     * 把农历三元组落到指定农历年，自动处理两种"该年没有这一天"：
     * 该年无对应闰月退到本体月，该月天数不足退到月末（如腊月三十→廿九即除夕）。
     *
     * @param parts 农历三元组，可为 null
     * @param lunarYear 目标农历年
     * @return 对应阳历日期；parts 为 null 时返回 null
     */
    public static LocalDate lunarToSolar(LunarParts parts, int lunarYear) {
        if (parts == null) {
            return null;
        }
        int month = parts.leap() ? -parts.month() : parts.month();
        if (LunarMonth.fromYm(lunarYear, month) == null) {
            month = parts.month();
        }
        int day = Math.min(parts.day(), LunarMonth.fromYm(lunarYear, month).getDayCount());
        return lunarToSolar(lunarYear, month < 0 ? -month : month, day, month < 0);
    }

    /**
     * 求 baseSolar 的农历月日在 from（含）之后最近一次对应的阳历日期。
     * <p>
     * 候选农历年从 from 所属农历年起逐年试：from 所在农历年的该日已过时，次年必然命中，故最多两轮。
     *
     * @param baseSolar 基准阳历日期（其农历月日即重复口径）
     * @param from 起始日（含）
     * @return 下一次对应的阳历日期；入参缺失时返回 null
     */
    public static LocalDate nextLunarOccurrence(LocalDate baseSolar, LocalDate from) {
        if (baseSolar == null || from == null) {
            return null;
        }
        LunarParts parts = solarToLunarParts(baseSolar);
        int candidateYear = solarToLunarYear(from);
        for (int offset = 0; offset < 2; offset++) {
            LocalDate candidate = lunarToSolar(parts, candidateYear + offset);
            if (candidate != null && !candidate.isBefore(from)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * 按农历口径（农历月，闰月排在本体月之后，再按日）比较两个阳历日期在同一农历年内的先后。
     * <p>
     * 农历串本身不含年，跨年序列仍须以阳历日期为真值排序；本比较器用于"同月同日"的农历口径下
     * 谁先到期（如十一月初十 vs 腊月廿二）与农历视图内的行序。
     *
     * @param left  左侧阳历日期，null 排在最后
     * @param right 右侧阳历日期，null 排在最后
     * @return 负数表示 left 的农历月日更早
     */
    public static int compareByLunarMonthDay(LocalDate left, LocalDate right) {
        if (left == null || right == null) {
            return left == right ? 0 : (left == null ? 1 : -1);
        }
        LunarParts a = solarToLunarParts(left);
        LunarParts b = solarToLunarParts(right);
        int month = Integer.compare(a.month(), b.month());
        if (month != 0) {
            return month;
        }
        int leap = Boolean.compare(a.leap(), b.leap());
        if (leap != 0) {
            return leap;
        }
        return Integer.compare(a.day(), b.day());
    }

    /**
     * 按农历全序（农历年 → 农历月 → 闰月后置 → 日）比较两个阳历日期，逐字段相同再退回阳历真值。
     * <p>
     * 农历元组对阳历日期单调，故本比较与按阳历比较同为时间序；差别在于排序键与本行展示的农历串同源，
     * 跨春节的行不会因阳历年与农历年相差 1 而和展示口径脱节。null 一律排在最后。
     *
     * @param left  左侧阳历日期
     * @param right 右侧阳历日期
     * @return 比较结果
     */
    public static int compareByLunarDate(LocalDate left, LocalDate right) {
        if (left == null || right == null) {
            return left == right ? 0 : (left == null ? 1 : -1);
        }
        LunarParts a = solarToLunarParts(left);
        LunarParts b = solarToLunarParts(right);
        int year = Integer.compare(a.year(), b.year());
        if (year != 0) {
            return year;
        }
        int monthDay = compareByLunarMonthDay(left, right);
        return monthDay != 0 ? monthDay : left.compareTo(right);
    }

    /**
     * 求 base 在 from（含）之后下一次重复的阳历落点，按 lunarBased 选择重复口径。
     *
     * @param base 基准阳历日期
     * @param from 起始日（含）
     * @param lunarBased true 按农历月日逐年反算，false 按阳历同月同日（平年 2月29日退 2月28日）
     * @return 下一次落点；入参缺失时返回 null
     */
    public static LocalDate nextOccurrence(LocalDate base, LocalDate from, boolean lunarBased) {
        if (base == null || from == null) {
            return null;
        }
        return lunarBased ? nextLunarOccurrence(base, from) : nextSolarOccurrence(base, from);
    }

    /**
     * 阳历口径的下一次同月同日
     */
    private static LocalDate nextSolarOccurrence(LocalDate base, LocalDate from) {
        for (int offset = 0; offset < 2; offset++) {
            int year = from.getYear() + offset;
            int day = Math.min(base.getDayOfMonth(), YearMonth.of(year, base.getMonthValue()).lengthOfMonth());
            LocalDate candidate = LocalDate.of(year, base.getMonthValue(), day);
            if (!candidate.isBefore(from)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * 解析农历日期串为月日口径，用于判定手填农历（AI 录入、历史自由文本）可否参与逐年重复计算。
     * <p>
     * 支持本仓库展示格式"丙寅年八月十五""乙巳年闰六月十五"（干支年与数字年一律忽略，只取月日），
     * 也支持"1986-8-15"这类数字串；月名与日名按本文件词表精确匹配，不接受"8月15日"等带后缀写法。
     *
     * @param lunarText 农历串，可为 null
     * @return 月日口径；空白、越界或无法识别时返回 null
     */
    public static LunarMonthDay parseLunarMonthDay(String lunarText) {
        if (lunarText == null || lunarText.isBlank()) {
            return null;
        }
        String text = lunarText.trim().replace(" ", "");
        int yearIdx = text.indexOf('年');
        if (yearIdx >= 0) {
            text = text.substring(yearIdx + 1);
        }
        int monthIdx = text.indexOf('月');
        if (monthIdx > 0) {
            return parseChineseMonthDay(text.substring(0, monthIdx), text.substring(monthIdx + 1));
        }
        return parseNumericMonthDay(text);
    }

    /**
     * 中文月日形态："闰六月十五"、"八月十五"
     */
    private static LunarMonthDay parseChineseMonthDay(String monthPart, String dayPart) {
        boolean leap = monthPart.startsWith("闰");
        String monthName = leap ? monthPart.substring(1) : monthPart;
        int month = indexOf(LUNAR_MONTH_NAMES, monthName);
        if (month < 0) {
            month = parseDigit(monthName);
        }
        int day = indexOf(LUNAR_DAY_NAMES, dayPart);
        if (day < 0) {
            day = parseDigit(dayPart);
        }
        return month >= 1 && month <= 12 && day >= 1 && day <= 30
                ? new LunarMonthDay(month, day, leap) : null;
    }

    /**
     * 数字形态："1986-8-15"、"8-15"
     */
    private static LunarMonthDay parseNumericMonthDay(String text) {
        String[] parts = text.split("-");
        if (parts.length < 2) {
            return null;
        }
        String[] pair = Arrays.copyOfRange(parts, parts.length - 2, parts.length);
        int month = parseDigit(pair[0]);
        int day = parseDigit(pair[1]);
        return month >= 1 && month <= 12 && day >= 1 && day <= 30
                ? new LunarMonthDay(month, day, false) : null;
    }

    private static int indexOf(String[] names, String value) {
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(value)) {
                return i + 1;
            }
        }
        return -1;
    }

    private static int parseDigit(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static Lunar lunarOf(LocalDate solarDate) {
        return Solar.fromYmd(solarDate.getYear(), solarDate.getMonthValue(), solarDate.getDayOfMonth())
                .getLunar();
    }

    /**
     * 由阳历三元组构造与前端一致的农历展示串：干支年 + 中文月 + 中文日（闰月自动带"闰"前缀）。
     */
    private static String textOf(int year, int month, int day) {
        return textOf(lunarOf(LocalDate.of(year, month, day)));
    }

    private static String textOf(Lunar lunar) {
        return lunar.getYearInGanZhi() + "年" + lunar.getMonthInChinese() + "月" + lunar.getDayInChinese();
    }
}
