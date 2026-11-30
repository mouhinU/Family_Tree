package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.service.DeathAnniversaryDomainService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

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
}
