package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.FamilyGenerationDTO;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.FamilyGeneration;
import com.mouhin.family.tree.domain.event.GenerationUpdatedEvent;
import com.mouhin.family.tree.domain.repository.FamilyGenerationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 辈分批量保存应用服务单元测试：覆盖批量上限、世代范围负向分支与三种落库分支。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@ExtendWith(MockitoExtension.class)
class FamilyGenerationApplicationServiceTest {

    private static final Long FAMILY_ID = 7L;

    @Mock
    private FamilyGenerationRepository familyGenerationRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private FamilyGenerationApplicationService service;

    // ========== 批量上限 ==========

    @Test
    void saveGenerations_overBatchCap_throwsBeforeTouchingRepository() {
        List<FamilyGenerationDTO> dtos = LongStream.rangeClosed(1, FamilyTreeConsts.MAX_BATCH_SIZE + 1L)
                .mapToObj(g -> dto((int) g, "辈" + g))
                .toList();

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.saveGenerations(FAMILY_ID, dtos));

        assertTrue(ex.getMessage().contains("单次最多提交" + FamilyTreeConsts.MAX_BATCH_SIZE + "个辈分"));
        verifyNoInteractions(familyGenerationRepository);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void saveGenerations_emptyOrNull_noWritesAndNoEvent() {
        service.saveGenerations(FAMILY_ID, List.of());
        service.saveGenerations(FAMILY_ID, null);

        verifyNoInteractions(familyGenerationRepository);
        verifyNoInteractions(eventPublisher);
    }

    // ========== 世代范围 ==========

    @Test
    void saveGenerations_nullGeneration_throws() {
        FamilyGenerationDTO dto = new FamilyGenerationDTO();
        dto.setName("始");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.saveGenerations(FAMILY_ID, List.of(dto)));

        assertTrue(ex.getMessage().contains("世代不能为空"));
    }

    @Test
    void saveGenerations_generationOverDepth_throws() {
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveGenerations(
                FAMILY_ID, List.of(dto(FamilyTreeConsts.MAX_GENERATION_DEPTH + 1, "远"))));

        assertTrue(ex.getMessage().contains("世代范围为 1 ~ " + FamilyTreeConsts.MAX_GENERATION_DEPTH));
    }

    // ========== 落库分支 ==========

    @Test
    void saveGenerations_existingBlankName_removesRowAndPublishesEvent() {
        when(familyGenerationRepository.findByFamilyIdAndGeneration(FAMILY_ID, 3))
                .thenReturn(existing(3, "旧字辈"));

        service.saveGenerations(FAMILY_ID, List.of(dto(3, "  ")));

        verify(familyGenerationRepository).removeById(300L);
        verify(familyGenerationRepository, never()).save(any());
        verify(eventPublisher).publishEvent(any(GenerationUpdatedEvent.class));
    }

    @Test
    void saveGenerations_existingWithName_updatesTrimmedName() {
        when(familyGenerationRepository.findByFamilyIdAndGeneration(FAMILY_ID, 2))
                .thenReturn(existing(2, "旧字辈"));

        service.saveGenerations(FAMILY_ID, List.of(dto(2, " 新字辈 ")));

        ArgumentCaptor<FamilyGeneration> captor = ArgumentCaptor.forClass(FamilyGeneration.class);
        verify(familyGenerationRepository).update(captor.capture());
        assertEquals("新字辈", captor.getValue().getName());
        assertNull(captor.getValue().getCreateTime());
    }

    @Test
    void saveGenerations_missingRow_insertsWithFamilyId() {
        when(familyGenerationRepository.findByFamilyIdAndGeneration(FAMILY_ID, 1)).thenReturn(null);

        service.saveGenerations(FAMILY_ID, List.of(dto(1, "始")));

        ArgumentCaptor<FamilyGeneration> captor = ArgumentCaptor.forClass(FamilyGeneration.class);
        verify(familyGenerationRepository).save(captor.capture());
        assertEquals(FAMILY_ID, captor.getValue().getFamilyId());
        assertEquals(1, captor.getValue().getGeneration().intValue());
        assertEquals("始", captor.getValue().getName());
    }

    @Test
    void listGenerations_mapsEntitiesToDto() {
        FamilyGeneration entity = existing(4, "第四世");
        when(familyGenerationRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of(entity));

        List<FamilyGenerationDTO> result = service.listGenerations(FAMILY_ID);

        assertEquals(1, result.size());
        assertEquals(300L, result.get(0).getId().longValue());
        assertEquals(4, result.get(0).getGeneration().intValue());
        assertEquals("第四世", result.get(0).getName());
    }

    // ========== 夹具 ==========

    private FamilyGenerationDTO dto(int generation, String name) {
        FamilyGenerationDTO dto = new FamilyGenerationDTO();
        dto.setGeneration(generation);
        dto.setName(name);
        return dto;
    }

    private FamilyGeneration existing(int generation, String name) {
        FamilyGeneration entity = new FamilyGeneration();
        entity.setId(300L);
        entity.setFamilyId(FAMILY_ID);
        entity.setGeneration(generation);
        entity.setName(name);
        return entity;
    }
}
