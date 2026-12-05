package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.application.service.TimelineApplicationService;
import com.mouhin.family.tree.application.service.FamilyNodeVisibilityApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.common.dto.TimelineEventVO;
import com.mouhin.family.tree.common.result.Result;
import com.mouhin.family.tree.domain.entity.TimelineEvent;
import com.mouhin.family.tree.web.controller.BaseController;
import com.mouhin.family.tree.web.security.RequireFamilyManager;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 家族动态时间线控制器
 *
 * @author Family-Tree
 * @date 2026-08-09
 */
@Slf4j
@RestController
@RequestMapping("/api/timeline")
public class TimelineController extends BaseController {

    private final TimelineApplicationService timelineApplicationService;
    private final FamilyNodeVisibilityApplicationService visibilityService;

    public TimelineController(TimelineApplicationService timelineApplicationService,
                              FamilyNodeVisibilityApplicationService visibilityService) {
        this.timelineApplicationService = timelineApplicationService;
        this.visibilityService = visibilityService;
    }

    /**
     * 获取家族时间线事件列表（分页）
     *
     * @param year      指定年份（可选，不传则返回全部年份的事件）
     * @param eventType 事件类型过滤（可选：BIRTH/DEATH/MARRIAGE/ACTIVITY）
     * @param page      当前页码，默认1
     * @param size      每页大小，默认50
     * @param session   HTTP会话
     * @return 分页后的时间线事件
     */
    @GetMapping
    public Result<PageResult<TimelineEventVO>> getTimeline(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String eventType,
            @RequestParam(defaultValue = "" + FamilyTreeConsts.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + FamilyTreeConsts.TIMELINE_DEFAULT_PAGE_SIZE) int size,
            HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        Long userId = getCurrentUserId(session);
        Set<Long> visibleNodeIds = visibilityService.resolveDetailVisibleNodeIds(familyId, userId);
        Set<Long> visibleRelationIds = visibilityService.resolveVisibleRelationIds(familyId, visibleNodeIds);

        List<TimelineEvent> events = loadEvents(familyId, year, eventType);

        // 节点事件按可见节点过滤；关系事件要求关系仍存在且两端均可见
        List<TimelineEvent> visibleEvents = events.stream()
                .filter(event -> isEventVisible(event, visibleNodeIds, visibleRelationIds))
                .toList();

        // 转换为前端格式
        List<TimelineEventVO> eventVOs = new ArrayList<>(visibleEvents.size());
        for (TimelineEvent event : visibleEvents) {
            eventVOs.add(toTimelineEventVO(event));
        }

        // 分页处理
        long total = eventVOs.size();
        int fromIndex = (page - 1) * size;
        List<TimelineEventVO> pageRecords;
        if (fromIndex >= total) {
            pageRecords = new ArrayList<>();
        } else {
            int toIndex = (int) Math.min(fromIndex + size, total);
            pageRecords = new ArrayList<>(eventVOs.subList(fromIndex, toIndex));
        }

        log.info("Timeline query: familyId={}, year={}, eventType={}, page={}, size={}, totalEvents={}",
                familyId, year, eventType, page, size, total);

        PageResult<TimelineEventVO> pageResult = new PageResult<>(pageRecords, total, page, size);
        return Result.success(pageResult);
    }

    /**
     * 按事件类型或年份取事件列表，并在两者同时给定时补上按 eventType 查询缺省的年份过滤。
     *
     * @param familyId  家族ID
     * @param year      指定年份，可为空
     * @param eventType 事件类型，可为空
     * @return 待可见性过滤的原始事件
     */
    private List<TimelineEvent> loadEvents(Long familyId, Integer year, String eventType) {
        if (eventType == null || eventType.isBlank()) {
            return timelineApplicationService.listEventsByYear(familyId, year);
        }
        List<TimelineEvent> events = timelineApplicationService.listEvents(familyId, eventType);
        if (year == null) {
            return events;
        }
        return events.stream()
                .filter(e -> e.getEventDate() != null && e.getEventDate().getYear() == year)
                .toList();
    }

    private static TimelineEventVO toTimelineEventVO(TimelineEvent event) {
        return new TimelineEventVO(
                event.getEventDate() != null ? event.getEventDate().toString() : "",
                event.getEventType(),
                event.getDescription(),
                event.getNodeId(),
                event.getRelationId(),
                event.getNewlyAdded(),
                event.getId());
    }

    private boolean isEventVisible(TimelineEvent event, Set<Long> visibleNodeIds,
                                   Set<Long> visibleRelationIds) {
        if (visibleNodeIds == null) {
            return true;
        }
        if (event.getRelationId() != null) {
            return visibleRelationIds != null && visibleRelationIds.contains(event.getRelationId());
        }
        return event.getNodeId() != null && visibleNodeIds.contains(event.getNodeId());
    }

    /**
     * 存量数据回填（将现有节点/关系/活动的日期数据写入时间线表）
     *
     * @param session HTTP会话
     * @return 回填的事件数量
     */
    @PostMapping("/backfill")
    @RequireFamilyManager
    public Result<Integer> backfill(HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        int count = timelineApplicationService.backfill(familyId);
        log.info("Timeline backfill: familyId={}, count={}", familyId, count);
        return Result.success(count);
    }
}
