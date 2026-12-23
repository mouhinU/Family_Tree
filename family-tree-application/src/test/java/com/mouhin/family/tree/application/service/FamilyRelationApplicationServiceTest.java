package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.FamilyRelationDTO;
import com.mouhin.family.tree.common.enums.BirthCalendarEnum;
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
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.same;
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
        verify(timelineApplicationService).recordMarriageEvent(same(relation),
                eq("张三"), eq("李四"), eq(false));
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

    @Test
    void createRelation_parentChild_syncsChildGenerationAndCascades() {
        FamilyNode parent = node(1L, 2);
        FamilyNode child = node(2L, 9);
        when(familyNodeRepository.findById(1L)).thenReturn(parent);
        when(familyNodeRepository.findById(2L)).thenReturn(child);
        when(familyNodeRepository.update(any(FamilyNode.class))).thenReturn(1);
        stubSaveAssigningId(77L);

        Long created = service.createRelation(FAMILY_ID, USER_ID, "testUser", "127.0.0.1",
                createDto(RelationTypeEnum.PARENT_CHILD.getCode()));

        assertEquals(77L, created);
        assertEquals(3, child.getGeneration());
        verify(familyNodeApplicationService).syncDescendantGenerations(FAMILY_ID, 2L, 3);
        verify(relationValidationDomainService, never()).validateSpouseRelation(any(), any(),
                any(), any(), any());
        verify(generationRepairService).repairIfUnmanaged(FAMILY_ID);
        verify(eventPublisher, times(2)).publishEvent(any(Object.class));
        verify(versionControlDomainService).recordRelationCreate(any(FamilyRelation.class),
                eq(USER_ID), eq("testUser"), eq("127.0.0.1"));
        verifyNoInteractions(timelineApplicationService);
    }

    @Test
    void createRelation_spouse_alignsGenerationAndRecordsMarriageTimeline() {
        FamilyNode husband = node(1L, 3);
        FamilyNode wife = node(2L, 1);
        husband.setName("张三");
        wife.setName("李四");
        when(familyNodeRepository.findById(1L)).thenReturn(husband);
        when(familyNodeRepository.findById(2L)).thenReturn(wife);
        when(familyNodeRepository.update(wife)).thenReturn(1);
        stubSaveAssigningId(78L);
        FamilyRelationDTO dto = createDto(RelationTypeEnum.SPOUSE.getCode());
        dto.setMarriageDate(LocalDate.of(1990, 6, 1));

        assertEquals(78L, service.createRelation(FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto));

        assertEquals(3, wife.getGeneration());
        verify(relationValidationDomainService).validateSpouseRelation(eq(FAMILY_ID), eq(1L),
                eq(2L), any(), any());
        verify(timelineApplicationService).recordMarriageEvent(any(FamilyRelation.class),
                eq("张三"), eq("李四"), eq(true));
    }

    @Test
    void createRelation_spouseSyncLockConflict_stopsBeforeSave() {
        when(familyNodeRepository.findById(1L)).thenReturn(node(1L, 3));
        when(familyNodeRepository.findById(2L)).thenReturn(node(2L, 1));
        when(familyNodeRepository.update(any(FamilyNode.class))).thenReturn(0);

        assertThrows(ConflictException.class, () -> service.createRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1",
                createDto(RelationTypeEnum.SPOUSE.getCode())));

        verify(familyRelationRepository, never()).save(any(FamilyRelation.class));
        verifyNoInteractions(eventPublisher, versionControlDomainService);
    }

    @Test
    void createRelation_missingNodeFamily_stopsBeforeVisibilityCheck() {
        when(familyNodeRepository.findById(1L)).thenReturn(null);

        BusinessException error = assertThrows(BusinessException.class, () -> service.createRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1",
                createDto(RelationTypeEnum.PARENT_CHILD.getCode())));

        assertEquals("起始节点不存在或无权操作", error.getMessage());
        verifyNoInteractions(visibilityService, familyRelationRepository);
    }

    @Test
    void createRelation_selfRelation_isRejected() {
        when(familyNodeRepository.findById(1L)).thenReturn(node(1L, 1));
        FamilyRelationDTO dto = createDto(RelationTypeEnum.SPOUSE.getCode());
        dto.setToNodeId(1L);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createRelation(FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto));

        assertEquals("不能与自身建立关系", error.getMessage());
        verify(familyRelationRepository, never()).save(any(FamilyRelation.class));
    }

    @Test
    void createRelation_duplicate_isRejected() {
        when(familyNodeRepository.findById(1L)).thenReturn(node(1L, 1));
        when(familyNodeRepository.findById(2L)).thenReturn(node(2L, 1));
        when(familyRelationRepository.existsRelation(FAMILY_ID, 1L, 2L,
                RelationTypeEnum.PARENT_CHILD.getCode())).thenReturn(true);

        BusinessException error = assertThrows(BusinessException.class, () -> service.createRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1",
                createDto(RelationTypeEnum.PARENT_CHILD.getCode())));

        assertEquals("该关系已存在", error.getMessage());
        verify(familyRelationRepository, never()).save(any(FamilyRelation.class));
    }

    @Test
    void createRelation_divorceBeforeMarriage_isRejectedBeforeGenerationSync() {
        when(familyNodeRepository.findById(1L)).thenReturn(node(1L, 1));
        when(familyNodeRepository.findById(2L)).thenReturn(node(2L, 1));
        FamilyRelationDTO dto = createDto(RelationTypeEnum.ADOPTION.getCode());
        dto.setMarriageDate(LocalDate.of(2010, 1, 1));
        dto.setDivorceDate(LocalDate.of(2009, 1, 1));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createRelation(FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto));

        assertEquals("离异日期不能早于结婚日期", error.getMessage());
        verify(familyNodeRepository, never()).update(any(FamilyNode.class));
        verify(familyRelationRepository, never()).save(any(FamilyRelation.class));
    }

    @Test
    void createRelation_marriageRecordedByLunar_savesCalendarCodeBesideDate() {
        when(familyNodeRepository.findById(1L)).thenReturn(node(1L, 3));
        when(familyNodeRepository.findById(2L)).thenReturn(node(2L, 3));
        stubSaveAssigningId(79L);
        FamilyRelationDTO dto = createDto(RelationTypeEnum.SPOUSE.getCode());
        dto.setMarriageDate(LocalDate.of(1990, 5, 20));
        dto.setMarriageCalendar(BirthCalendarEnum.LUNAR.getCode());
        dto.setDivorceDate(LocalDate.of(2001, 3, 4));
        dto.setDivorceCalendar(BirthCalendarEnum.SOLAR.getCode());

        service.createRelation(FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto);

        ArgumentCaptor<FamilyRelation> saved = ArgumentCaptor.forClass(FamilyRelation.class);
        verify(familyRelationRepository).save(saved.capture());
        assertEquals(BirthCalendarEnum.LUNAR.getCode(), saved.getValue().getMarriageCalendar());
        assertEquals(BirthCalendarEnum.SOLAR.getCode(), saved.getValue().getDivorceCalendar());
    }

    @Test
    void createRelation_calendarWithoutDate_dropsCodeInsteadOfStoringOrphan() {
        when(familyNodeRepository.findById(1L)).thenReturn(node(1L, 3));
        when(familyNodeRepository.findById(2L)).thenReturn(node(2L, 3));
        stubSaveAssigningId(80L);
        FamilyRelationDTO dto = createDto(RelationTypeEnum.SPOUSE.getCode());
        dto.setMarriageCalendar(BirthCalendarEnum.LUNAR.getCode());

        service.createRelation(FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto);

        ArgumentCaptor<FamilyRelation> saved = ArgumentCaptor.forClass(FamilyRelation.class);
        verify(familyRelationRepository).save(saved.capture());
        assertNull(saved.getValue().getMarriageCalendar());
    }

    @Test
    void updateRelation_invalidCalendarCode_isRejectedBeforeUpdate() {
        FamilyRelation relation = relation(RelationTypeEnum.SPOUSE.getCode());
        when(familyRelationRepository.findById(RELATION_ID)).thenReturn(relation);
        FamilyRelationDTO dto = dto(4);
        dto.setMarriageDate(LocalDate.of(1990, 5, 20));
        dto.setMarriageCalendar(3);

        assertThrows(BusinessException.class, () -> service.updateRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto));

        verify(familyRelationRepository, never()).update(any(FamilyRelation.class));
    }

    @Test
    void updateRelation_calendarWithoutDate_keepsOriginalCode() {
        FamilyRelation relation = relation(RelationTypeEnum.SPOUSE.getCode());
        relation.setMarriageCalendar(BirthCalendarEnum.LUNAR.getCode());
        when(familyRelationRepository.findById(RELATION_ID)).thenReturn(relation);
        FamilyRelationDTO dto = dto(4);
        dto.setMarriageCalendar(BirthCalendarEnum.SOLAR.getCode());

        FamilyRelationDTO result = service.updateRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto);

        assertEquals(BirthCalendarEnum.LUNAR.getCode(), result.getMarriageCalendar());
    }

    @Test
    void updateRelation_dateWithCalendar_overwritesBothTogether() {
        FamilyRelation relation = relation(RelationTypeEnum.SPOUSE.getCode());
        relation.setMarriageDate(LocalDate.of(1988, 2, 2));
        relation.setMarriageCalendar(BirthCalendarEnum.LUNAR.getCode());
        when(familyRelationRepository.findById(RELATION_ID)).thenReturn(relation);
        FamilyRelationDTO dto = dto(4);
        dto.setMarriageDate(LocalDate.of(1990, 5, 20));
        dto.setMarriageCalendar(BirthCalendarEnum.SOLAR.getCode());

        FamilyRelationDTO result = service.updateRelation(
                FAMILY_ID, USER_ID, "testUser", "127.0.0.1", dto);

        assertEquals(LocalDate.of(1990, 5, 20), result.getMarriageDate());
        assertEquals(BirthCalendarEnum.SOLAR.getCode(), result.getMarriageCalendar());
    }

    private void stubSaveAssigningId(Long id) {
        when(familyRelationRepository.save(any(FamilyRelation.class))).thenAnswer(invocation -> {
            FamilyRelation relation = invocation.getArgument(0);
            relation.setId(id);
            return relation;
        });
    }

    private static FamilyNode node(Long id, int generation) {
        FamilyNode node = new FamilyNode();
        node.setId(id);
        node.setFamilyId(FAMILY_ID);
        node.setGeneration(generation);
        return node;
    }

    private FamilyRelationDTO createDto(Integer relationType) {
        FamilyRelationDTO dto = new FamilyRelationDTO();
        dto.setFromNodeId(1L);
        dto.setToNodeId(2L);
        dto.setRelationType(relationType);
        return dto;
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
