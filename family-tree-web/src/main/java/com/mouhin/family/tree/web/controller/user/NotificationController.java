package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.application.service.NotificationApplicationService;
import com.mouhin.family.tree.web.controller.BaseController;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.NotificationVO;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.common.result.Result;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 通知管理控制器
 *
 * @author Family-Tree
 * @date 2026-08-27
 */
@RestController
@RequestMapping("/api/notification")
public class NotificationController extends BaseController {

    private final NotificationApplicationService notificationApplicationService;

    public NotificationController(NotificationApplicationService notificationApplicationService) {
        this.notificationApplicationService = notificationApplicationService;
    }

    /**
     * 分页查询当前用户的通知列表
     */
    @GetMapping("/list")
    public Result<PageResult<NotificationVO>> list(
            @RequestParam(defaultValue = "" + FamilyTreeConsts.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + FamilyTreeConsts.DEFAULT_PAGE_SIZE) int size,
            HttpSession session) {
        Long userId = getCurrentUserId(session);
        PageResult<NotificationVO> pageResult = notificationApplicationService.listNotifications(userId, page, size);
        pageResult.getRecords().forEach(vo -> vo.setTimeAgo(formatTimeAgo(vo.getCreateTime())));
        return Result.success(pageResult);
    }

    /**
     * 获取当前用户未读通知数量
     */
    @GetMapping("/unread-count")
    public Result<Long> unreadCount(HttpSession session) {
        Long userId = getCurrentUserId(session);
        long count = notificationApplicationService.countUnread(userId);
        return Result.success(count);
    }

    /**
     * 标记单条通知为已读
     */
    @PostMapping("/{id}/read")
    public Result<Void> markAsRead(@PathVariable Long id, HttpSession session) {
        notificationApplicationService.markAsRead(id, getCurrentUserId(session));
        return Result.success(null);
    }

    /**
     * 标记当前用户所有通知为已读
     */
    @PostMapping("/read-all")
    public Result<Void> markAllAsRead(HttpSession session) {
        Long userId = getCurrentUserId(session);
        notificationApplicationService.markAllAsRead(userId);
        return Result.success(null);
    }

    private String formatTimeAgo(LocalDateTime time) {
        if (time == null) {
            return "";
        }
        Duration duration = Duration.between(time, LocalDateTime.now());
        long minutes = duration.toMinutes();
        if (minutes < 1) {
            return "刚刚";
        }
        if (minutes < 60) {
            return minutes + "分钟前";
        }
        long hours = duration.toHours();
        if (hours < 24) {
            return hours + "小时前";
        }
        long days = duration.toDays();
        if (days < 30) {
            return days + "天前";
        }
        return time.toLocalDate().toString();
    }
}
