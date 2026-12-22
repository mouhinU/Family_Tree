package com.mouhin.family.tree.domain.service;

import com.mouhin.family.tree.common.enums.BirthCalendarEnum;
import com.mouhin.family.tree.common.util.LunarSolarUtil;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 生日提醒计算领域服务。
 * <p>
 * 根据节点出生日期，计算未来 N 天内即将到来的生日。
 * 与忌日提醒不同，生日仅统计健在成员。
 * <p>
 * 重复口径由录入历法决定：以阴历录入（{@code birthCalendar = 2}）的节点按农历月日逐年反算阳历，
 * 其余按阳历同月同日。农历月日在阳历上逐年漂移，故阴历录入若按阳历重复会连年错位。
 *
 * @author Family-Tree
 * @date 2026-08-30
 */
@Slf4j
@Service
public class BirthdayReminderDomainService {

    /**
     * 计算未来 N 天内即将到来的生日列表
     *
     * @param livingNodes 健在节点列表（deathDate 为空）
     * @param days        提前天数（含今天）
     * @return 生日信息列表，按下一次生日升序排列
     */
    public List<BirthdayInfo> calculateUpcoming(List<FamilyNode> livingNodes, int days) {
        LocalDate today = LocalDate.now();
        List<BirthdayInfo> result = new ArrayList<>();

        for (FamilyNode node : livingNodes) {
            BirthdayInfo info = buildInfo(node, today, days);
            if (info != null) {
                result.add(info);
            }
        }

        result.sort(Comparator.comparing(BirthdayInfo::getNextDate)
                .thenComparingLong(BirthdayInfo::getDaysUntil));
        return result;
    }

    /**
     * 单个节点的下一次生日，落在提醒窗口内才返回
     */
    private BirthdayInfo buildInfo(FamilyNode node, LocalDate today, int days) {
        try {
            LocalDate birthDate = node.getBirthDate();
            if (birthDate == null || node.isDeceased()) {
                return null;
            }
            boolean lunarBased = isLunarBased(node.getBirthCalendar());
            LocalDate nextDate = LunarSolarUtil.nextOccurrence(birthDate, today, lunarBased);
            if (nextDate == null) {
                return null;
            }
            long daysUntil = ChronoUnit.DAYS.between(today, nextDate);
            if (daysUntil < 0 || daysUntil > days) {
                return null;
            }
            return new BirthdayInfo(node.getId(), node.getName(), birthDate,
                    nextDate.getYear() - birthDate.getYear(), daysUntil, nextDate,
                    LunarSolarUtil.solarToLunar(birthDate), lunarBased);
        } catch (Exception e) {
            log.warn("Failed to calculate birthday for node {}: {}", node.getId(), e.getMessage());
            return null;
        }
    }

    /**
     * 录入历法是否阴历：null（V38 前的历史行）与非法码值一律按阳历口径重复
     */
    private static boolean isLunarBased(Integer birthCalendar) {
        return birthCalendar != null && birthCalendar == BirthCalendarEnum.LUNAR.getCode();
    }

    /**
     * 生日信息结果对象
     */
    @Getter
    public static class BirthdayInfo {

        private final Long nodeId;
        private final String nodeName;
        private final LocalDate birthDate;
        private final int age;
        private final long daysUntil;

        /** 下一次生日在阳历上的落点（阴历录入时为逐年反算的对应日） */
        private final LocalDate nextDate;

        /** 农历生日展示串，由阳历真值推导 */
        private final String lunarBirthDate;

        /** 本次重复口径是否农历 */
        private final boolean lunarBased;

        /**
         * 构造生日信息
         *
         * @param nodeId        节点ID
         * @param nodeName      节点名称
         * @param birthDate     出生日期
         * @param age           即将到来的岁数
         * @param daysUntil     距今天数
         * @param nextDate      下一次生日的阳历落点
         * @param lunarBirthDate 农历生日串
         * @param lunarBased    是否按农历重复
         */
        public BirthdayInfo(Long nodeId, String nodeName, LocalDate birthDate, int age, long daysUntil,
                            LocalDate nextDate, String lunarBirthDate, boolean lunarBased) {
            this.nodeId = nodeId;
            this.nodeName = nodeName;
            this.birthDate = birthDate;
            this.age = age;
            this.daysUntil = daysUntil;
            this.nextDate = nextDate;
            this.lunarBirthDate = lunarBirthDate;
            this.lunarBased = lunarBased;
        }
    }
}
