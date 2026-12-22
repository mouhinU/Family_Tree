package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.BirthdayReminderVO;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.service.BirthdayReminderDomainService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 生日提醒应用服务单元测试。
 * 覆盖：未来生日查询（正常映射/空结果）。
 *
 * @author Family-Tree
 * @date 2026-08-31
 */
@ExtendWith(MockitoExtension.class)
class BirthdayReminderApplicationServiceTest {

    private static final Long FAMILY_ID = 100L;
    private static final Long USER_ID = 5L;

    @Mock
    private FamilyNodeRepository familyNodeRepository;

    @Mock
    private BirthdayReminderDomainService birthdayReminderDomainService;

    @Mock
    private FamilyNodeVisibilityApplicationService visibilityService;

    @InjectMocks
    private BirthdayReminderApplicationService birthdayReminderApplicationService;

    @BeforeEach
    void setUp() {
        lenient().when(visibilityService.resolveDetailVisibleNodeIds(FAMILY_ID, USER_ID)).thenReturn(null);
    }

    @Test
    void getUpcoming_success() {
        FamilyNode node = new FamilyNode();
        node.setId(1L);
        node.setFamilyId(FAMILY_ID);
        when(familyNodeRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of(node));

        LocalDate birthDate = LocalDate.of(1990, 5, 20);
        BirthdayReminderDomainService.BirthdayInfo info =
                new BirthdayReminderDomainService.BirthdayInfo(1L, "张三", birthDate, 36, 3,
                        LocalDate.of(2027, 5, 20), "庚午年四月初七", false);
        when(birthdayReminderDomainService.calculateUpcoming(List.of(node), 7))
                .thenReturn(List.of(info));

        List<BirthdayReminderVO> result = birthdayReminderApplicationService.getUpcoming(FAMILY_ID, USER_ID, 7);

        assertEquals(1, result.size());
        BirthdayReminderVO vo = result.get(0);
        assertEquals(1L, vo.getNodeId());
        assertEquals("张三", vo.getName());
        assertEquals("1990-05-20", vo.getBirthDate());
        assertEquals(36, vo.getAge());
        assertEquals(3, vo.getDaysUntil());
        assertEquals("2027-05-20", vo.getNextDate());
        assertEquals("庚午年四月初七", vo.getLunarBirthDate());
        assertEquals("阳历", vo.getCalendarDesc());
    }

    /**
     * 阴历录入者的下发口径：nextDate 为逐年反算的阳历落点，calendarDesc 标注阴历
     */
    @Test
    void getUpcoming_lunarEntry_mapsLunarFields() {
        FamilyNode node = new FamilyNode();
        node.setId(2L);
        when(familyNodeRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of(node));
        when(birthdayReminderDomainService.calculateUpcoming(List.of(node), 7)).thenReturn(List.of(
                new BirthdayReminderDomainService.BirthdayInfo(2L, "李四", LocalDate.of(1986, 9, 18),
                        40, 5, LocalDate.of(2026, 10, 1), "丙寅年八月十五", true)));

        BirthdayReminderVO vo = birthdayReminderApplicationService.getUpcoming(FAMILY_ID, USER_ID, 7).get(0);

        assertEquals("1986-09-18", vo.getBirthDate());
        assertEquals("2026-10-01", vo.getNextDate());
        assertEquals("丙寅年八月十五", vo.getLunarBirthDate());
        assertEquals("阴历", vo.getCalendarDesc());
    }

    @Test
    void getUpcoming_empty() {
        when(familyNodeRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of());
        when(birthdayReminderDomainService.calculateUpcoming(List.of(), 7)).thenReturn(List.of());

        assertTrue(birthdayReminderApplicationService.getUpcoming(FAMILY_ID, USER_ID, 7).isEmpty());
        verify(birthdayReminderDomainService).calculateUpcoming(List.of(), 7);
    }

    @Test
    void getUpcoming_filtersInvisibleNodesBeforeCalculation() {
        FamilyNode visible = new FamilyNode();
        visible.setId(1L);
        FamilyNode hidden = new FamilyNode();
        hidden.setId(2L);
        when(familyNodeRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of(visible, hidden));
        when(visibilityService.resolveDetailVisibleNodeIds(FAMILY_ID, USER_ID)).thenReturn(Set.of(1L));
        when(birthdayReminderDomainService.calculateUpcoming(List.of(visible), 7)).thenReturn(List.of());

        assertTrue(birthdayReminderApplicationService.getUpcoming(FAMILY_ID, USER_ID, 7).isEmpty());

        verify(birthdayReminderDomainService).calculateUpcoming(List.of(visible), 7);
    }

    @Test
    void getUpcoming_nullBirthDate_mapsToNull() {
        FamilyNode node = new FamilyNode();
        node.setId(1L);
        when(familyNodeRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of(node));

        BirthdayReminderDomainService.BirthdayInfo info =
                new BirthdayReminderDomainService.BirthdayInfo(1L, "张三", null, 30, 0, null, null, false);
        when(birthdayReminderDomainService.calculateUpcoming(List.of(node), 7))
                .thenReturn(List.of(info));

        List<BirthdayReminderVO> result = birthdayReminderApplicationService.getUpcoming(FAMILY_ID, USER_ID, 7);

        assertNull(result.get(0).getBirthDate());
        assertNull(result.get(0).getNextDate());
        assertNull(result.get(0).getLunarBirthDate());
    }
}
