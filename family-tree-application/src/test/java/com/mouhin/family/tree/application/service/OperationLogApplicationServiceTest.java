package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.OperationLogDTO;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.domain.entity.OperationLog;
import com.mouhin.family.tree.domain.repository.OperationLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 操作日志应用服务单元测试：覆盖分页参数的上限夹紧与越界归一（C4 要求拼进 LIMIT/OFFSET 的值受控）、
 * 空结果不发查询、以及操作类型过滤词的空白归一。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@ExtendWith(MockitoExtension.class)
class OperationLogApplicationServiceTest {

    private static final Long FAMILY_ID = 100L;
    private static final String TYPE_LOGIN = "LOGIN";

    @Mock
    private OperationLogRepository operationLogRepository;

    @InjectMocks
    private OperationLogApplicationService operationLogApplicationService;

    @Test
    void listLogs_sizeOverCap_clampedToMaxPageSize() {
        when(operationLogRepository.countByFamilyId(FAMILY_ID, TYPE_LOGIN)).thenReturn(1L);
        when(operationLogRepository.findByFamilyId(eq(FAMILY_ID), eq(TYPE_LOGIN), anyInt(), anyInt()))
                .thenReturn(List.of(logEntry()));

        operationLogApplicationService.listLogs(FAMILY_ID, TYPE_LOGIN, 3, 5000);

        ArgumentCaptor<Integer> offsetCaptor = ArgumentCaptor.forClass(Integer.class);
        ArgumentCaptor<Integer> sizeCaptor = ArgumentCaptor.forClass(Integer.class);
        verify(operationLogRepository).findByFamilyId(eq(FAMILY_ID), eq(TYPE_LOGIN),
                offsetCaptor.capture(), sizeCaptor.capture());
        assertEquals(100, sizeCaptor.getValue().intValue());
        assertEquals(200, offsetCaptor.getValue().intValue());
    }

    @Test
    void listLogs_nonPositivePageAndSize_normalizedBeforeOffset() {
        when(operationLogRepository.countByFamilyId(FAMILY_ID, null)).thenReturn(1L);
        when(operationLogRepository.findByFamilyId(eq(FAMILY_ID), any(), anyInt(), anyInt()))
                .thenReturn(List.of(logEntry()));

        PageResult<OperationLogDTO> result = operationLogApplicationService.listLogs(FAMILY_ID, null, -5, 0);

        ArgumentCaptor<Integer> offsetCaptor = ArgumentCaptor.forClass(Integer.class);
        verify(operationLogRepository).findByFamilyId(eq(FAMILY_ID), any(), offsetCaptor.capture(), eq(1));
        assertTrue(offsetCaptor.getValue() >= 0, "页码越界不得产生负 OFFSET：" + offsetCaptor.getValue());
        assertEquals(1, result.getPage());
        assertEquals(1, result.getSize());
    }

    @Test
    void listLogs_blankOperationTypeFilter_treatedAsNoFilter() {
        when(operationLogRepository.countByFamilyId(FAMILY_ID, null)).thenReturn(1L);
        when(operationLogRepository.findByFamilyId(FAMILY_ID, null, 0, 20)).thenReturn(List.of(logEntry()));

        operationLogApplicationService.listLogs(FAMILY_ID, "   ", 1, 20);

        verify(operationLogRepository).findByFamilyId(FAMILY_ID, null, 0, 20);
    }

    @Test
    void listLogs_noRecords_skipsQueryAndEchoesNormalizedPage() {
        when(operationLogRepository.countByFamilyId(FAMILY_ID, TYPE_LOGIN)).thenReturn(0L);

        PageResult<OperationLogDTO> result = operationLogApplicationService.listLogs(FAMILY_ID, TYPE_LOGIN, 0, 5000);

        assertTrue(result.getRecords().isEmpty());
        assertEquals(1, result.getPage());
        assertEquals(100, result.getSize());
        verify(operationLogRepository, never()).findByFamilyId(anyLong(), any(), anyInt(), anyInt());
    }

    private static OperationLog logEntry() {
        OperationLog entry = new OperationLog();
        entry.setId(1L);
        entry.setFamilyId(FAMILY_ID);
        entry.setUserId(1L);
        entry.setUsername("tester");
        entry.setOperationType(TYPE_LOGIN);
        entry.setOperationDesc("登录");
        entry.setCreateTime(LocalDateTime.now());
        return entry;
    }
}
