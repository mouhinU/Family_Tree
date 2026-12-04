package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.NotificationVO;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.domain.entity.Notification;
import com.mouhin.family.tree.domain.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 通知应用服务
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Service
public class NotificationApplicationService {

    /**
     * 分页单页条数上限（C4：拼接进 LIMIT 的 size 必须受上限常量约束）
     */
    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationRepository notificationRepository;

    public NotificationApplicationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    /**
     * 分页查询用户通知
     *
     * @param userId 用户ID
     * @param page   页码（从1开始，小于1按1处理）
     * @param size   每页大小（夹到 1~{@value #MAX_PAGE_SIZE}）
     * @return 分页结果（不含相对时间文案，由展示层填充）
     */
    public PageResult<NotificationVO> listNotifications(Long userId, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        long total = notificationRepository.countByUserId(userId);
        if (total == 0) {
            return new PageResult<>(List.of(), 0L, safePage, safeSize);
        }
        int offset = (safePage - 1) * safeSize;
        List<Notification> notifications = notificationRepository.findByUserId(userId, offset, safeSize);
        List<NotificationVO> voList = notifications.stream()
                .map(this::toVO)
                .collect(Collectors.toList());
        return new PageResult<>(voList, total, safePage, safeSize);
    }

    /**
     * 统计用户未读通知数量
     *
     * @param userId 用户ID
     * @return 未读数量
     */
    public long countUnread(Long userId) {
        return notificationRepository.countUnreadByUserId(userId);
    }

    /**
     * 标记单条通知为已读
     *
     * @param notificationId 通知ID
     * @param userId         用户ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void markAsRead(Long notificationId, Long userId) {
        notificationRepository.markAsRead(notificationId, userId);
    }

    /**
     * 标记用户全部通知为已读
     *
     * @param userId 用户ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void markAllAsRead(Long userId) {
        notificationRepository.markAllAsRead(userId);
    }

    private NotificationVO toVO(Notification notification) {
        NotificationVO vo = new NotificationVO();
        vo.setId(notification.getId());
        vo.setFamilyId(notification.getFamilyId());
        vo.setUserId(notification.getUserId());
        vo.setTitle(notification.getTitle());
        vo.setContent(notification.getContent());
        vo.setNotificationType(notification.getNotificationType());
        vo.setRelatedId(notification.getRelatedId());
        vo.setRead(notification.getRead());
        vo.setCreateTime(notification.getCreateTime());
        return vo;
    }
}
