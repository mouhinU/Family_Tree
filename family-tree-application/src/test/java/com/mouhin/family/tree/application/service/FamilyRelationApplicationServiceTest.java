package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.FamilyRelationDTO;
import com.mouhin.family.tree.common.enums.RelationTypeEnum;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.common.exception.ConflictException;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import com.mouhin.family.tree.domain.service.RelationValidationDomainService;
import com.mouhin.family.tree.domain.service.VersionControlDomainService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 族谱关系应用服务乐观锁测试。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@ExtendWith(MockitoExtension.class)
class FamilyRelationApplicationServiceTest {

    private static final Long FAMILY_ID = 100L;
    private static final Long USER_ID = 1L;
    private static final Long RELATION_ID = 10L;

    @Mock
    private FamilyRelationRepository familyRelationRepository;
    @Mock
    private FamilyNodeRepository familyNodeRepository;
    @Mock
    private RelationValidationDomainService relationValidationDomainService;
    @Mock
    private FamilyNodeApplicationService familyNodeApplicationService;
    @Mock
    private FamilyTreeApplicationService familyTreeApplicationService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private VersionControlDomainService versionControlDomainService;
    @Mock
    private TimelineApplicationService timelineApplicationService;
    @Mock
    private FamilyNodeVisibilityApplicationService visibilityService;
    @Mock
    private GenerationRepairApplicationService generationRepairService;

    @InjectMocks
    private FamilyRelationApplicationService service;

    @BeforeEach
    void setUp() {
        lenient().when(familyRelationRepository.update(any(FamilyRelation.class))).thenAnswer(invocation -> {
            FamilyRelation relation = invocation.getArgument(0);
            relation.setVersion(relation.getVersion() == null ? 1 : relation.getVersion() + 1);
            return 1;
        });
    }

    @Test
    void updateRelation_nullVersion_isRejectedBeforeUpdate() {
        FamilyRelationDTO dto = dto(null);

        ConflictException exception = assertThrows(ConflictException.class, () -> service.updateRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto));

        assertEquals(FamilyTreeConsts.OPTIMISTIC_LOCK_VERSION_REQUIRED_MESSAGE, exception.getMessage());
        verifyNoInteractions(familyRelationRepository, eventPublisher, versionControlDomainService);
    }

    @Test
    void updateRelation_staleVersion_stopsBeforeEventsAndHistory() {
        FamilyRelation relation = relation(RelationTypeEnum.SPOUSE.getCode());
        when(familyRelationRepository.findById(RELATION_ID)).thenReturn(relation);
        when(familyRelationRepository.update(any(FamilyRelation.class))).thenReturn(0);

        ConflictException exception = assertThrows(ConflictException.class, () -> service.updateRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto(3)));

        assertEquals(FamilyTreeConsts.OPTIMISTIC_LOCK_CONFLICT_MESSAGE, exception.getMessage());
        verifyNoInteractions(eventPublisher, versionControlDomainService, timelineApplicationService);
    }

    @Test
    void updateRelation_otherFamily_failsBeforeUpdate() {
        FamilyRelation relation = relation(RelationTypeEnum.PARENT_CHILD.getCode());
        relation.setFamilyId(200L);
        when(familyRelationRepository.findById(RELATION_ID)).thenReturn(relation);

        assertThrows(BusinessException.class, () -> service.updateRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto(4)));

        verify(familyRelationRepository, never()).update(any(FamilyRelation.class));
    }

    @Test
    void updateRelation_success_returnsNewVersionAndRecordsHistory() {
        FamilyRelation relation = relation(RelationTypeEnum.SPOUSE.getCode());
        relation.setMarriageDate(LocalDate.of(2000, 1, 1));
        FamilyNode fromNode = new FamilyNode();
        fromNode.setName("张三");
        FamilyNode toNode = new FamilyNode();
        toNode.setName("李四");
        when(familyRelationRepository.findById(RELATION_ID)).thenReturn(relation);
        when(familyNodeRepository.findById(1L)).thenReturn(fromNode);
        when(familyNodeRepository.findById(2L)).thenReturn(toNode);
        FamilyRelationDTO dto = dto(4);
        dto.setMarriageDate(LocalDate.of(2001, 2, 3));
        dto.setDivorceDate(LocalDate.of(2010, 4, 5));
        dto.setDivorced(true);
        dto.setMarriageOrder(2);

        FamilyRelationDTO updated = service.updateRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto);

        assertEquals(5, updated.getVersion());
        assertEquals(dto.getMarriageDate(), updated.getMarriageDate());
        assertEquals(dto.getDivorceDate(), updated.getDivorceDate());
        assertEquals(Boolean.TRUE, updated.getDivorced());
        assertEquals(2, updated.getMarriageOrder());
        verify(eventPublisher, times(2)).publishEvent(any(Object.class));
        verify(versionControlDomainService).recordRelationUpdate(any(), any(), eq(USER_ID),
                eq("testUser"), eq("127.0.0.1"));
        verify(timelineApplicationService).recordMarriageEvent(eq(FAMILY_ID), eq(RELATION_ID),
                eq("张三"), eq("李四"), eq(dto.getMarriageDate()), eq(false));
    }

    @Test
    void updateRelation_divorceBeforeMarriage_stopsBeforeUpdate() {
        FamilyRelation relation = relation(RelationTypeEnum.SPOUSE.getCode());
        when(familyRelationRepository.findById(RELATION_ID)).thenReturn(relation);
        FamilyRelationDTO dto = dto(4);
        dto.setMarriageDate(LocalDate.of(2010, 1, 1));
        dto.setDivorceDate(LocalDate.of(2009, 1, 1));

        assertThrows(BusinessException.class, () -> service.updateRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto));

        verify(familyRelationRepository, never()).update(any(FamilyRelation.class));
        verifyNoInteractions(eventPublisher, versionControlDomainService, timelineApplicationService);
    }

    private FamilyRelation relation(Integer relationType) {
        FamilyRelation relation = new FamilyRelation();
        relation.setId(RELATION_ID);
        relation.setFamilyId(FAMILY_ID);
        relation.setUserId(USER_ID);
        relation.setFromNodeId(1L);
        relation.setToNodeId(2L);
        relation.setRelationType(relationType);
        relation.setVersion(4);
        return relation;
    }

    private FamilyRelationDTO dto(Integer version) {
        FamilyRelationDTO dto = new FamilyRelationDTO();
        dto.setId(RELATION_ID);
        dto.setVersion(version);
        dto.setMarriageOrder(1);
        return dto;
    }
}
