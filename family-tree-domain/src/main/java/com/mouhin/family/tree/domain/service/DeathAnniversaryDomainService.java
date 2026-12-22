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
 * 忌日计算领域服务。
 * <p>
 * 根据已故节点的去世日期，计算未来 N 天内即将到来的忌日。
 * 重复口径与生日提醒同构：以阴历录入（{@code deathCalendar = 2}）的节点按农历月日逐年反算，
 * 其余按阳历同月同日；忌日在传统族俗里多以农历计，故录入历法必须落库而非仅作展示串。
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Slf4j
@Service
public class DeathAnniversaryDomainService {

    /**
     * 计算未来 N 天内即将到来的忌日列表
     *
     * @param deceasedNodes 已故节点列表（deathDate 不为空）
     * @param days          提前天数（含今天）
     * @return 忌日信息列表，按剩余天数升序排列
     */
    public List<AnniversaryInfo> calculateUpcoming(List<FamilyNode> deceasedNodes,
                                                   int days) {
        LocalDate today = LocalDate.now();
        List<AnniversaryInfo> result = new ArrayList<>();

        for (FamilyNode node : deceasedNodes) {
            AnniversaryInfo info = buildInfo(node, today, days);
            if (info != null) {
                result.add(info);
            }
        }

        result.sort(Comparator.comparing(AnniversaryInfo::getAnniversaryDate)
                .thenComparingLong(AnniversaryInfo::getDaysUntil));
        return result;
    }

    /**
     * 单个节点的下一次忌日，落在提醒窗口内才返回
     */
    private AnniversaryInfo buildInfo(FamilyNode node, LocalDate today, int days) {
        try {
            LocalDate deathDate = node.getDeathDate();
            if (deathDate == null) {
                return null;
            }
            boolean lunarBased = node.getDeathCalendar() != null
                    && node.getDeathCalendar() == BirthCalendarEnum.LUNAR.getCode();
            LocalDate anniversaryDate = LunarSolarUtil.nextOccurrence(deathDate, today, lunarBased);
            if (anniversaryDate == null) {
                return null;
            }
            long daysUntil = ChronoUnit.DAYS.between(today, anniversaryDate);
            if (daysUntil < 0 || daysUntil > days) {
                return null;
            }
            return new AnniversaryInfo(node.getId(), node.getName(), deathDate, anniversaryDate,
                    daysUntil, LunarSolarUtil.solarToLunar(deathDate), lunarBased);
        } catch (Exception e) {
            log.warn(
                    "Failed to calculate death anniversary for node {}: {}",
                    node.getId(), e.getMessage());
            return null;
        }
    }

    /**
     * 忌日信息结果对象
     */
    @Getter
    public static class AnniversaryInfo {

        private final Long nodeId;
        private final String nodeName;
        private final LocalDate deathDate;
        private final LocalDate anniversaryDate;
        private final long daysUntil;

        /** 农历忌日展示串，由阳历真值推导 */
        private final String lunarDeathDate;

        /** 本次重复口径是否农历 */
        private final boolean lunarBased;

        /**
         * 构造忌日信息
         *
         * @param nodeId          节点ID
         * @param nodeName        节点名称
         * @param deathDate       去世日期
         * @param anniversaryDate 今年/明年的忌日日期
         * @param daysUntil       距今天数
         */
        public AnniversaryInfo(Long nodeId, String nodeName,
                               LocalDate deathDate,
                               LocalDate anniversaryDate,
                               long daysUntil, String lunarDeathDate, boolean lunarBased) {
            this.nodeId = nodeId;
            this.nodeName = nodeName;
            this.deathDate = deathDate;
            this.anniversaryDate = anniversaryDate;
            this.daysUntil = daysUntil;
            this.lunarDeathDate = lunarDeathDate;
            this.lunarBased = lunarBased;
        }
    }
}
