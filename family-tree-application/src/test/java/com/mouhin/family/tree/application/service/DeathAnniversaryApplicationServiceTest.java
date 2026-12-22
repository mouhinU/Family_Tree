package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.service.DeathAnniversaryDomainService.AnniversaryInfo;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.service.DeathAnniversaryDomainService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 忌日提醒可见性单元测试。
 *
 * @author Family-Tree
 * @date 2026-11-28
 */
@ExtendWith(MockitoExtension.class)
class DeathAnniversaryApplicationServiceTest {

    private static final Long FAMILY_ID = 100L;
    private static final Long USER_ID = 5L;

    @Mock
    private FamilyNodeRepository familyNodeRepository;

    @Mock
    private DeathAnniversaryDomainService deathAnniversaryDomainService;

    @Mock
    private FamilyNodeVisibilityApplicationService visibilityService;

    @InjectMocks
    private DeathAnniversaryApplicationService service;

    @Test
    void getUpcoming_filtersInvisibleNodesBeforeCalculation() {
        FamilyNode visible = new FamilyNode();
        visible.setId(1L);
        FamilyNode hidden = new FamilyNode();
        hidden.setId(2L);
        when(familyNodeRepository.findDeceasedByFamilyId(FAMILY_ID)).thenReturn(List.of(visible, hidden));
        when(visibilityService.resolveDetailVisibleNodeIds(FAMILY_ID, USER_ID)).thenReturn(Set.of(1L));
        when(deathAnniversaryDomainService.calculateUpcoming(List.of(visible), 7)).thenReturn(List.of());

        assertTrue(service.getUpcoming(FAMILY_ID, USER_ID, 7).isEmpty());

        verify(deathAnniversaryDomainService).calculateUpcoming(List.of(visible), 7);
    }

    @Test
    void getUpcoming_mapsLunarFields() {
        when(familyNodeRepository.findDeceasedByFamilyId(FAMILY_ID)).thenReturn(List.of());
        when(deathAnniversaryDomainService.calculateUpcoming(List.of(), 7)).thenReturn(List.of(
                new AnniversaryInfo(9L, "蒙祖", LocalDate.of(1986, 9, 18), LocalDate.of(2026, 9, 25),
                        3, "丙寅年八月十五", true),
                new AnniversaryInfo(10L, "蒙奶", LocalDate.of(1990, 3, 5), LocalDate.of(2026, 3, 8),
                        0, "庚午年二月初九", false)));

        List<DeathAnniversaryApplicationService.DeathAnniversaryDTO> result =
                service.getUpcoming(FAMILY_ID, USER_ID, 7);

        assertEquals(2, result.size());
        assertEquals("1986-09-18", result.get(0).getDeathDate());
        assertEquals("2026-09-25", result.get(0).getNextDate());
        assertEquals("丙寅年八月十五", result.get(0).getLunarDeathDate());
        assertEquals("阴历", result.get(0).getCalendarDesc());
        assertEquals("阳历", result.get(1).getCalendarDesc());
    }

    @Test
    void getUpcoming_nullAnniversaryDate_mapsToNullTexts() {
        when(familyNodeRepository.findDeceasedByFamilyId(FAMILY_ID)).thenReturn(List.of());
        when(deathAnniversaryDomainService.calculateUpcoming(List.of(), 7)).thenReturn(List.of(
                new AnniversaryInfo(11L, "缺日期", null, null, 0, null, false)));

        DeathAnniversaryApplicationService.DeathAnniversaryDTO dto =
                service.getUpcoming(FAMILY_ID, USER_ID, 7).get(0);

        assertNull(dto.getDeathDate());
        assertNull(dto.getNextDate());
        assertNull(dto.getLunarDeathDate());
        assertEquals("阳历", dto.getCalendarDesc());
    }
}
