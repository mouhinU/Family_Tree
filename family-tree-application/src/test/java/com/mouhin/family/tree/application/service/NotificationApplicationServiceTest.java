package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.NotificationVO;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.domain.entity.Notification;
import com.mouhin.family.tree.domain.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 通知应用服务单元测试。
 * 覆盖：分页上限夹取、总数为 0 短路、VO 字段映射与相对时间文案归属、已读操作委派。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@ExtendWith(MockitoExtension.class)
class NotificationApplicationServiceTest {

    private static final Long USER_ID = 7L;
    // 夹具刻意保留类内常量（不引 FamilyTreeConsts）：断言的是「越界夹取」这一行为值，与生产常量解耦
    private static final int MAX_PAGE_SIZE = 100;

    @Mock
    private NotificationRepository notificationRepository;

    @InjectMocks
    private NotificationApplicationService service;

    @Test
    void list_clampsOversizedRequestAndMapsVoWithoutTimeAgo() {
        when(notificationRepository.countByUserId(USER_ID)).thenReturn(1L);
        when(notificationRepository.findByUserId(USER_ID, 0, MAX_PAGE_SIZE)).thenReturn(List.of(notification()));

        PageResult<NotificationVO> result = service.listNotifications(USER_ID, 1, 5000);

        assertEquals(MAX_PAGE_SIZE, result.getSize());
        assertEquals(1, result.getPage());
        NotificationVO vo = result.getRecords().get(0);
        assertEquals(42L, vo.getId());
        assertEquals("标题", vo.getTitle());
        assertEquals(Boolean.FALSE, vo.getRead());
        assertNull(vo.getTimeAgo());
    }

    @Test
    void list_zeroTotalShortCircuitsQuery() {
        when(notificationRepository.countByUserId(USER_ID)).thenReturn(0L);

        PageResult<NotificationVO> result = service.listNotifications(USER_ID, 3, 20);

        assertTrue(result.getRecords().isEmpty());
        assertEquals(0L, result.getTotal());
        assertEquals(3, result.getPage());
        assertEquals(20, result.getSize());
        verify(notificationRepository, never()).findByUserId(anyLong(), anyInt(), anyInt());
    }

    @Test
    void list_normalizesNonPositivePageAndSize() {
        when(notificationRepository.countByUserId(USER_ID)).thenReturn(1L);
        when(notificationRepository.findByUserId(USER_ID, 0, 1)).thenReturn(List.of(notification()));

        PageResult<NotificationVO> result = service.listNotifications(USER_ID, 0, 0);

        assertEquals(1, result.getPage());
        assertEquals(1, result.getSize());
        verify(notificationRepository).findByUserId(USER_ID, 0, 1);
        assertEquals(1, result.getRecords().size());
    }

    @Test
    void list_computesOffsetFromClampedSize() {
        when(notificationRepository.countByUserId(USER_ID)).thenReturn(150L);
        when(notificationRepository.findByUserId(anyLong(), anyInt(), anyInt())).thenReturn(List.of());

        service.listNotifications(USER_ID, 2, 60);

        verify(notificationRepository).findByUserId(USER_ID, 60, 60);
    }

    @Test
    void countUnread_delegatesToRepository() {
        when(notificationRepository.countUnreadByUserId(USER_ID)).thenReturn(4L);

        assertEquals(4L, service.countUnread(USER_ID));
    }

    @Test
    void markAsRead_delegatesWithUserIdScope() {
        service.markAsRead(42L, USER_ID);

        verify(notificationRepository).markAsRead(42L, USER_ID);
    }

    @Test
    void markAllAsRead_delegatesToRepository() {
        service.markAllAsRead(USER_ID);

        verify(notificationRepository).markAllAsRead(USER_ID);
    }

    private Notification notification() {
        Notification notification = new Notification();
        notification.setId(42L);
        notification.setFamilyId(100L);
        notification.setUserId(USER_ID);
        notification.setTitle("标题");
        notification.setContent("内容");
        notification.setNotificationType("SYSTEM");
        notification.setRelatedId(9L);
        notification.setRead(false);
        notification.setCreateTime(LocalDateTime.of(2026, 12, 4, 10, 0));
        return notification;
    }
}
