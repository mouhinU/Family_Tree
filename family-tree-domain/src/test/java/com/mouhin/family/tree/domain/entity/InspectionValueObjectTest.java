package com.mouhin.family.tree.domain.entity;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * 巡检值对象按值比较单元测试：校验三个 `Inspection*` 值对象的 `equals` / `hashCode` 语义一致。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
class InspectionValueObjectTest {

    private static final long TOTAL = 7L;
    private static final int MAX_NODE_COUNT = 500;
    private static final int MAX_FAMILY_MEMBERS = 200;

    @Test
    void equals_sameTotalAndSamples_returnsTrue() {
        InspectionFinding left = finding(List.of(sample(1L, "账号A", "缺失家族")));
        InspectionFinding right = finding(List.of(sample(1L, "账号A", "缺失家族")));

        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
    }

    @Test
    void equals_differentTotalOrSamples_returnsFalse() {
        InspectionFinding baseline = finding(List.of(sample(1L, "账号A", "缺失家族")));
        InspectionFinding otherTotal = finding(List.of(sample(1L, "账号A", "缺失家族")), TOTAL + 1);
        InspectionFinding otherSample = finding(List.of(sample(2L, "账号B", "重复绑定")));

        assertNotEquals(baseline, otherTotal);
        assertNotEquals(baseline, otherSample);
        assertNotEquals(baseline, null);
        assertNotEquals(baseline, "not-a-finding");
    }

    @Test
    void empty_sameValueAsZeroTotalFinding() {
        assertEquals(InspectionFinding.empty(), finding(Collections.emptyList(), 0L));
    }

    @Test
    void equals_sameQuotaLimits_returnsTrue() {
        InspectionQuota left = new InspectionQuota(MAX_NODE_COUNT, MAX_FAMILY_MEMBERS);
        InspectionQuota right = new InspectionQuota(MAX_NODE_COUNT, MAX_FAMILY_MEMBERS);

        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertEquals(left, left);
    }

    @Test
    void equals_differentQuotaLimits_returnsFalse() {
        InspectionQuota baseline = new InspectionQuota(MAX_NODE_COUNT, MAX_FAMILY_MEMBERS);

        assertNotEquals(baseline, new InspectionQuota(MAX_NODE_COUNT + 1, MAX_FAMILY_MEMBERS));
        assertNotEquals(baseline, new InspectionQuota(MAX_NODE_COUNT, MAX_FAMILY_MEMBERS + 1));
        assertNotEquals(baseline, new InspectionSample(1L, "节点A", "超限"));
    }

    private static InspectionFinding finding(List<InspectionSample> samples) {
        return new InspectionFinding(TOTAL, samples);
    }

    private static InspectionFinding finding(List<InspectionSample> samples, long total) {
        return new InspectionFinding(total, samples);
    }

    private static InspectionSample sample(Long refId, String subject, String detail) {
        return new InspectionSample(refId, subject, detail);
    }
}
