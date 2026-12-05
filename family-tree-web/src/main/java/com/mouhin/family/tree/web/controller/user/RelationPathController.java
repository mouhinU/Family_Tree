package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.web.controller.BaseController;
import com.mouhin.family.tree.application.service.FamilyNodeApplicationService;
import com.mouhin.family.tree.application.service.FamilyNodeVisibilityApplicationService;
import com.mouhin.family.tree.application.service.FamilyRelationApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.FamilyRelationDTO;
import com.mouhin.family.tree.common.dto.RelationPathStepVO;
import com.mouhin.family.tree.common.dto.RelationPathVO;
import com.mouhin.family.tree.common.result.Result;
import com.mouhin.family.tree.domain.event.OperationPerformedEvent;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

/**
 * 关系路径分析控制器。
 * <p>
 * 输入两个节点ID，使用 BFS 计算它们之间的最短关系路径。
 *
 * @author Family-Tree
 * @date 2026-08-04
 */
@RestController
@RequestMapping("/api/relation-path")
public class RelationPathController extends BaseController {

    private final FamilyRelationApplicationService familyRelationService;
    private final FamilyNodeApplicationService familyNodeService;
    private final FamilyNodeVisibilityApplicationService visibilityService;
    private final ApplicationEventPublisher eventPublisher;

    public RelationPathController(FamilyRelationApplicationService familyRelationService,
                                  FamilyNodeApplicationService familyNodeService,
                                  FamilyNodeVisibilityApplicationService visibilityService,
                                  ApplicationEventPublisher eventPublisher) {
        this.familyRelationService = familyRelationService;
        this.familyNodeService = familyNodeService;
        this.visibilityService = visibilityService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 计算两个节点之间的最短关系路径
     *
     * @param fromNodeId 起始节点ID
     * @param toNodeId   目标节点ID
     */
    @GetMapping
    public Result<RelationPathVO> findPath(
            @RequestParam Long fromNodeId,
            @RequestParam Long toNodeId,
            HttpSession session,
            HttpServletRequest request) {
        Long familyId = getCurrentFamilyId(session);
        Long userId = getCurrentUserId(session);
        visibilityService.assertDetailVisible(familyId, userId, fromNodeId);
        visibilityService.assertDetailVisible(familyId, userId, toNodeId);

        // 仅使用两端节点均可见的关系构建邻接表，BFS 不会经过不可见节点
        var allRelations = familyRelationService.listAllRelations(familyId, userId);
        Map<Long, Long> parentMap = bfsParents(buildAdjacency(allRelations), fromNodeId, toNodeId);
        if (parentMap == null) {
            return Result.success(new RelationPathVO(false, "两个节点之间没有关系路径", null, null));
        }

        List<Long> path = tracePath(parentMap, toNodeId);

        // 获取节点名称
        var allNodes = familyNodeService.listNodes(familyId);
        Map<Long, String> nameMap = new HashMap<>();
        for (var node : allNodes) {
            nameMap.put(node.getId(), node.getName());
        }

        List<RelationPathStepVO> pathSteps = buildPathSteps(path, nameMap, allRelations);
        RelationPathVO result = new RelationPathVO(true, null, path.size(), pathSteps);

        String username = (String) session.getAttribute(FamilyTreeConsts.SESSION_USERNAME);
        String fromName = nameMap.getOrDefault(fromNodeId, "未知");
        String toName = nameMap.getOrDefault(toNodeId, "未知");
        eventPublisher.publishEvent(OperationPerformedEvent.of(userId, username, "RELATION_PATH",
                "关系路径分析: " + fromName + " → " + toName, "node", fromNodeId, familyId, getClientIp(request)));

        return Result.success(result);
    }

    /**
     * 构建双向邻接表：节点ID → [邻居ID, 关系类型, 关系ID]。
     *
     * @param relations 两端均可见的关系列表
     * @return 邻接表
     */
    private static Map<Long, List<long[]>> buildAdjacency(List<FamilyRelationDTO> relations) {
        Map<Long, List<long[]>> adjacency = new HashMap<>();
        for (FamilyRelationDTO rel : relations) {
            adjacency.computeIfAbsent(rel.getFromNodeId(), k -> new ArrayList<>())
                    .add(new long[]{rel.getToNodeId(), rel.getRelationType(), rel.getId()});
            adjacency.computeIfAbsent(rel.getToNodeId(), k -> new ArrayList<>())
                    .add(new long[]{rel.getFromNodeId(), rel.getRelationType(), rel.getId()});
        }
        return adjacency;
    }

    /**
     * 从起始节点 BFS 到目标节点，返回「节点 → 前驱节点」表。
     *
     * @param adjacency  双向邻接表
     * @param fromNodeId 起始节点ID
     * @param toNodeId   目标节点ID
     * @return 前驱表（起始节点前驱为 -1）；两节点不连通时返回 null
     */
    private static Map<Long, Long> bfsParents(Map<Long, List<long[]>> adjacency,
                                              long fromNodeId, long toNodeId) {
        Queue<Long> queue = new LinkedList<>();
        Map<Long, Long> parentMap = new HashMap<>();
        Set<Long> visited = new HashSet<>();

        queue.offer(fromNodeId);
        visited.add(fromNodeId);
        parentMap.put(fromNodeId, -1L);

        boolean found = false;
        while (!queue.isEmpty() && !found) {
            Long current = queue.poll();
            for (long[] neighbor : adjacency.getOrDefault(current, List.of())) {
                long nextId = neighbor[0];
                if (visited.contains(nextId)) {
                    continue;
                }
                visited.add(nextId);
                parentMap.put(nextId, current);
                queue.offer(nextId);
                if (nextId == toNodeId) {
                    return parentMap;
                }
            }
        }
        return null;
    }

    /**
     * 按前驱表回溯出从起始节点到目标节点的节点ID序列。
     *
     * @param parentMap 前驱表
     * @param toNodeId  目标节点ID
     * @return 路径上的节点ID，起始节点在首
     */
    private static List<Long> tracePath(Map<Long, Long> parentMap, long toNodeId) {
        List<Long> path = new ArrayList<>();
        Long current = toNodeId;
        while (current != -1L) {
            path.add(0, current);
            current = parentMap.get(current);
        }
        return path;
    }

    /**
     * 组装路径节点明细：名称取自节点表，连接关系取路径上相邻两端的关系。
     *
     * @param path         最短路径上的节点ID序列
     * @param nameMap      节点ID到姓名的映射
     * @param allRelations 可见关系列表
     * @return 路径节点明细
     */
    private static List<RelationPathStepVO> buildPathSteps(List<Long> path, Map<Long, String> nameMap,
                                                           List<FamilyRelationDTO> allRelations) {
        List<RelationPathStepVO> steps = new ArrayList<>(path.size());
        for (int i = 0; i < path.size(); i++) {
            Long nodeId = path.get(i);
            Integer relationType = null;
            Long relationId = null;
            if (i < path.size() - 1) {
                // 找到连接关系
                Long from = path.get(i);
                Long to = path.get(i + 1);
                for (FamilyRelationDTO rel : allRelations) {
                    if ((rel.getFromNodeId().equals(from) && rel.getToNodeId().equals(to))
                            || (rel.getFromNodeId().equals(to) && rel.getToNodeId().equals(from))) {
                        relationType = rel.getRelationType();
                        relationId = rel.getId();
                        break;
                    }
                }
            }
            steps.add(new RelationPathStepVO(nodeId, nameMap.getOrDefault(nodeId, "未知"),
                    relationType, relationId));
        }
        return steps;
    }
}
