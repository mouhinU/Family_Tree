package com.mouhin.family.tree.domain.service;

import com.mouhin.family.tree.common.dto.NodeDetailVO;
import com.mouhin.family.tree.common.dto.TreeNodeVO;
import com.mouhin.family.tree.common.util.LunarSolarUtil;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 族谱树构建领域服务。
 * <p>
 * 核心算法：从领域对象（节点 + 关系）构建前端展示所需的树形结构。
 * 包含血亲配偶识别、卫星配偶挂载、改嫁/续弦优先级等复杂业务规则。
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Service
public class FamilyTreeDomainService {

    /**
     * 从领域对象列表构建族谱树
     *
     * @param nodes     家族所有节点
     * @param relations 家族所有关系
     * @return 树形节点列表（可能有多个根节点）
     */
    public List<TreeNodeVO> buildTree(List<FamilyNode> nodes,
                                      List<FamilyRelation> relations) {
        if (nodes.isEmpty()) {
            return new ArrayList<>();
        }

        // 找出有父节点的节点（非根，含过继/收养）
        Set<Long> childIds = relations.stream()
                .filter(r -> r.isParentChild() || r.isAdoption())
                .map(FamilyRelation::getToNodeId)
                .collect(Collectors.toSet());

        // 预标记所有配偶关系中的"被添加方"（toNodeId），这些节点不作为独立根
        Set<Long> spouseAttachedIds = relations.stream()
                .filter(FamilyRelation::isSpouse)
                .map(FamilyRelation::getToNodeId)
                .collect(Collectors.toSet());

        List<FamilyNode> roots = nodes.stream()
                .filter(n -> !childIds.contains(n.getId()))
                .filter(n -> !spouseAttachedIds.contains(n.getId()))
                .toList();

        Map<Long, FamilyNode> nodeMap = nodes.stream()
                .collect(Collectors.toMap(FamilyNode::getId, n -> n, (a, b) -> a));

        // 预构建索引
        Map<Long, List<FamilyRelation>> spouseRelByNode = new HashMap<>();
        Map<Long, List<Long>> childIdsByParent = new HashMap<>();
        Map<Long, List<Long>> parentIdsByChild = new HashMap<>();
        buildRelationIndexes(relations, spouseRelByNode, childIdsByParent, parentIdsByChild);

        // 预计算：改嫁/续弦配偶的卫星挂载优先级
        Set<Long> contestedSpouseSet = new HashSet<>();
        Map<Long, Long> contestedPreferredHusband = new HashMap<>();
        calculateContestedSpouses(spouseRelByNode, contestedSpouseSet,
                contestedPreferredHusband);

        Set<Long> visited = new HashSet<>();
        Set<Long> globalSatelliteSpouseIds = new HashSet<>();
        TreeContext context = new TreeContext(spouseRelByNode, childIdsByParent, parentIdsByChild,
                nodeMap, childIds, visited, globalSatelliteSpouseIds, contestedSpouseSet,
                contestedPreferredHusband);
        List<TreeNodeVO> tree = new ArrayList<>();

        for (FamilyNode root : roots) {
            if (visited.contains(root.getId())) {
                continue;
            }
            TreeNodeVO vo = buildSubTree(root, context);
            tree.add(vo);
        }

        return tree;
    }

    /**
     * 以指定节点为根构建子树
     *
     * @param rootNode     子树根节点
     * @param allNodes     家族所有节点
     * @param allRelations 家族所有关系
     * @return 子树形视图对象
     */
    public TreeNodeVO buildSubTreeForNode(FamilyNode rootNode,
                                          List<FamilyNode> allNodes,
                                          List<FamilyRelation> allRelations) {
        Map<Long, FamilyNode> nodeMap = allNodes.stream()
                .collect(Collectors.toMap(FamilyNode::getId, n -> n, (a, b) -> a));

        Map<Long, List<FamilyRelation>> spouseRelByNode = new HashMap<>();
        Map<Long, List<Long>> childIdsByParent = new HashMap<>();
        Map<Long, List<Long>> parentIdsByChild = new HashMap<>();
        buildRelationIndexes(allRelations, spouseRelByNode, childIdsByParent, parentIdsByChild);

        Set<Long> childIds = allRelations.stream()
                .filter(r -> r.isParentChild() || r.isAdoption())
                .map(FamilyRelation::getToNodeId)
                .collect(Collectors.toSet());

        Set<Long> contestedSpouseSet = new HashSet<>();
        Map<Long, Long> contestedPreferredHusband = new HashMap<>();
        calculateContestedSpouses(spouseRelByNode, contestedSpouseSet,
                contestedPreferredHusband);

        return buildSubTree(rootNode, new TreeContext(spouseRelByNode, childIdsByParent,
                parentIdsByChild, nodeMap, childIds, new HashSet<>(), new HashSet<>(),
                contestedSpouseSet, contestedPreferredHusband));
    }

    /**
     * 构建单个节点的详情视图：包含基本信息、实体扩展字段（备注/农历/字字号讳/墓地/外嫁记录）
     * 及其全部配偶关系明细（按血亲 / 在婚 / 离异丧偶分组）。
     * <p>
     * 详情独立于树形结构返回，供详情弹窗按需查询；可见性收口由上层保证，
     * 仅对登录人有权查看的节点调用。
     *
     * @param node         目标节点
     * @param allNodes     家族所有节点
     * @param allRelations 家族所有关系
     * @return 节点详情视图对象
     */
    public NodeDetailVO buildNodeDetail(FamilyNode node,
                                        List<FamilyNode> allNodes,
                                        List<FamilyRelation> allRelations) {
        Map<Long, FamilyNode> nodeMap = allNodes.stream()
                .collect(Collectors.toMap(FamilyNode::getId, n -> n, (a, b) -> a));

        Map<Long, List<FamilyRelation>> spouseRelByNode = new HashMap<>();
        Map<Long, List<Long>> childIdsByParent = new HashMap<>();
        Map<Long, List<Long>> parentIdsByChild = new HashMap<>();
        buildRelationIndexes(allRelations, spouseRelByNode, childIdsByParent, parentIdsByChild);

        Set<Long> childIds = allRelations.stream()
                .filter(r -> r.isParentChild() || r.isAdoption())
                .map(FamilyRelation::getToNodeId)
                .collect(Collectors.toSet());
        // 所查看节点本身是否本支血亲（在亲子/过继链上）。仅当双方都是本支成员时，
        // 该配偶关系才是"血亲配偶·各留本支"（双血亲婚姻）；一方娶/嫁进门则为普通婚姻。
        boolean viewedNodeIsNative = childIds.contains(node.getId());

        NodeDetailVO detail = new NodeDetailVO();
        detail.setId(node.getId());
        detail.setVersion(node.getVersion());
        detail.setName(node.getName());
        detail.setGender(node.getGender());
        detail.setBirthDate(node.getBirthDate() != null ? node.getBirthDate().toString() : null);
        detail.setDeathDate(node.getDeathDate() != null ? node.getDeathDate().toString() : null);
        detail.setGeneration(node.getGeneration());
        detail.setBirthOrder(node.getBirthOrder());
        detail.setColorLabel(node.getColorLabel());
        detail.setRemark(node.getRemark());
        detail.setLunarBirthDate(node.getLunarBirthDate());
        detail.setBirthCalendar(node.getBirthCalendar());
        detail.setLunarDeathDate(node.getLunarDeathDate());
        detail.setZi(node.getZi());
        detail.setHao(node.getHao());
        detail.setHui(node.getHui());
        detail.setGraveLocation(node.getGraveLocation());
        detail.setSpouseName(node.getSpouseName());
        detail.setSpouseOriginFamily(node.getSpouseOriginFamily());

        for (FamilyRelation rel : spouseRelByNode.getOrDefault(node.getId(), List.of())) {
            Long spouseId = rel.getSpouseId(node.getId());
            FamilyNode spouseNode = nodeMap.get(spouseId);
            if (spouseNode == null) {
                continue;
            }
            boolean divorced = Boolean.TRUE.equals(rel.getDivorced())
                    || rel.getDivorceDate() != null;
            boolean widowed = Boolean.TRUE.equals(rel.getWidowed());

            NodeDetailVO.SpouseRelation row = new NodeDetailVO.SpouseRelation();
            row.setNodeId(spouseId);
            row.setName(spouseNode.getName());
            row.setRelationId(rel.getId());
            row.setVersion(rel.getVersion());
            row.setDivorced(divorced);
            row.setWidowed(widowed);
            row.setMarriageDate(rel.getMarriageDate() != null
                    ? rel.getMarriageDate().toString() : null);
            row.setDivorceDate(rel.getDivorceDate() != null
                    ? rel.getDivorceDate().toString() : null);

            if (viewedNodeIsNative && childIds.contains(spouseId)) {
                row.setBloodRelationLabel(
                        bloodRelationLabel(node.getId(), spouseId, parentIdsByChild));
                detail.getBloodSpouses().add(row);
            } else if (divorced) {
                // 离异（改嫁/再婚至他处）→ 前配偶；丧偶但未离异仍计入在婚组，由前端展示"丧偶"
                detail.getFormerSpouses().add(row);
            } else {
                detail.getSpouses().add(row);
            }
        }
        return detail;
    }

    /**
     * 构建子树（递归）
     */
    private TreeNodeVO buildSubTree(FamilyNode node, TreeContext context) {
        Map<Long, List<FamilyRelation>> spouseRelByNode = context.spouseRelByNode();
        Map<Long, List<Long>> childIdsByParent = context.childIdsByParent();
        Map<Long, List<Long>> parentIdsByChild = context.parentIdsByChild();
        Map<Long, FamilyNode> nodeMap = context.nodeMap();
        Set<Long> visited = context.visited();
        Set<Long> childIds = context.childIds();
        Set<Long> globalSatelliteSpouseIds = context.globalSatelliteSpouseIds();
        Set<Long> contestedSpouseSet = context.contestedSpouseSet();
        Map<Long, Long> contestedPreferredHusband = context.contestedPreferredHusband();
        if (visited.contains(node.getId())) {
            return toVO(node);
        }
        visited.add(node.getId());

        TreeNodeVO vo = toVO(node);

        List<FamilyRelation> spouseRelations =
                spouseRelByNode.getOrDefault(node.getId(), List.of());

        Set<Long> satelliteSpouseIds = new HashSet<>();

        // 血亲配偶：双方均为族谱成员，各自保留本支
        for (FamilyRelation rel : spouseRelations) {
            Long spouseId = rel.getSpouseId(node.getId());
            if (!childIds.contains(spouseId)) {
                continue;
            }
            FamilyNode spouseNode = nodeMap.get(spouseId);
            if (spouseNode == null) {
                continue;
            }
            boolean divorced = Boolean.TRUE.equals(rel.getDivorced())
                    || rel.getDivorceDate() != null;
            TreeNodeVO refVO = toVO(spouseNode);
            refVO.setRelationId(rel.getId());
            refVO.setDivorced(divorced);
            vo.getBloodSpouses().add(refVO);
        }

        // 第一遍：非离异（在婚 + 丧偶）→ 卫星配偶
        for (FamilyRelation rel : spouseRelations) {
            Long spouseId = rel.getSpouseId(node.getId());
            if (childIds.contains(spouseId)) {
                continue;
            }
            boolean divorced = Boolean.TRUE.equals(rel.getDivorced())
                    || rel.getDivorceDate() != null;
            if (divorced) {
                continue;
            }
            FamilyNode spouseNode = nodeMap.get(spouseId);
            if (spouseNode == null || visited.contains(spouseId)) {
                continue;
            }
            if (globalSatelliteSpouseIds.contains(spouseId)) {
                continue;
            }
            // 改嫁/续弦争议：只有优先丈夫才能挂载为卫星配偶
            if (contestedSpouseSet.contains(spouseId)
                    && !Objects.equals(
                    contestedPreferredHusband.get(spouseId), node.getId())) {
                continue;
            }
            visited.add(spouseId);
            satelliteSpouseIds.add(spouseId);
            globalSatelliteSpouseIds.add(spouseId);
            TreeNodeVO spouseVO = toVO(spouseNode);
            spouseVO.setRelationId(rel.getId());
            // 反向引用
            TreeNodeVO reverseRef = toVO(node);
            reverseRef.setRelationId(rel.getId());
            spouseVO.getSpouses().add(reverseRef);
            vo.getSpouses().add(spouseVO);
        }

        // 第二遍：离异/丧偶 → 前配偶
        for (FamilyRelation rel : spouseRelations) {
            Long spouseId = rel.getSpouseId(node.getId());
            if (childIds.contains(spouseId)) {
                continue;
            }
            boolean divorced = Boolean.TRUE.equals(rel.getDivorced())
                    || rel.getDivorceDate() != null;
            boolean widowed = Boolean.TRUE.equals(rel.getWidowed());
            if (!divorced && !widowed) {
                continue;
            }
            FamilyNode spouseNode = nodeMap.get(spouseId);
            if (spouseNode == null) {
                continue;
            }
            if (satelliteSpouseIds.contains(spouseId)) {
                continue;
            }
            if (divorced && globalSatelliteSpouseIds.contains(spouseId)) {
                continue;
            }
            TreeNodeVO formerVO = toVO(spouseNode);
            formerVO.setRelationId(rel.getId());
            formerVO.setDivorced(divorced);
            TreeNodeVO reverseRef = toVO(node);
            reverseRef.setRelationId(rel.getId());
            reverseRef.setDivorced(divorced);
            formerVO.getSpouses().add(reverseRef);
            vo.getFormerSpouses().add(formerVO);
        }

        // 收集子节点（本节点 + 卫星配偶的子女）
        Set<Long> parentIds = new HashSet<>();
        parentIds.add(node.getId());
        parentIds.addAll(satelliteSpouseIds);

        List<Long> childrenIds = parentIds.stream()
                .flatMap(pid -> childIdsByParent.getOrDefault(pid, List.of()).stream())
                .distinct()
                .collect(Collectors.toList());

        List<FamilyNode> childNodes = childrenIds.stream()
                .map(nodeMap::get)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(FamilyNode::getBirthOrder,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());

        for (FamilyNode childNode : childNodes) {
            TreeNodeVO childVO = buildSubTree(childNode, context);
            vo.getChildren().add(childVO);
        }

        return vo;
    }

    /**
     * 从全量关系列表构建三个查询索引
     */
    private void buildRelationIndexes(List<FamilyRelation> allRelations,
                                      Map<Long, List<FamilyRelation>> spouseRelByNode,
                                      Map<Long, List<Long>> childIdsByParent,
                                      Map<Long, List<Long>> parentIdsByChild) {
        for (FamilyRelation rel : allRelations) {
            if (rel.isSpouse()) {
                spouseRelByNode.computeIfAbsent(rel.getFromNodeId(),
                        k -> new ArrayList<>()).add(rel);
                spouseRelByNode.computeIfAbsent(rel.getToNodeId(),
                        k -> new ArrayList<>()).add(rel);
            } else if (rel.isParentChild() || rel.isAdoption()) {
                childIdsByParent.computeIfAbsent(rel.getFromNodeId(),
                        k -> new ArrayList<>()).add(rel.getToNodeId());
                parentIdsByChild.computeIfAbsent(rel.getToNodeId(),
                        k -> new ArrayList<>()).add(rel.getFromNodeId());
            }
        }
    }

    /**
     * 预计算改嫁/续弦场景中配偶的卫星挂载优先级。
     * 对每个有多段非离异婚姻的配偶，关系ID最大的丈夫优先获得卫星配偶卡片。
     */
    private void calculateContestedSpouses(
            Map<Long, List<FamilyRelation>> spouseRelByNode,
            Set<Long> contestedSpouseSet,
            Map<Long, Long> contestedPreferredHusband) {
        for (Map.Entry<Long, List<FamilyRelation>> entry
                : spouseRelByNode.entrySet()) {
            Long spouseId = entry.getKey();
            Long bestNodeId = null;
            Long bestRelId = null;
            int nonDivCount = 0;
            for (FamilyRelation rel : entry.getValue()) {
                boolean divorced = Boolean.TRUE.equals(rel.getDivorced())
                        || rel.getDivorceDate() != null;
                if (divorced) {
                    continue;
                }
                nonDivCount++;
                Long partnerId = rel.getSpouseId(spouseId);
                if (bestRelId == null || rel.getId() > bestRelId) {
                    bestRelId = rel.getId();
                    bestNodeId = partnerId;
                }
            }
            if (nonDivCount >= 2 && bestNodeId != null) {
                contestedSpouseSet.add(spouseId);
                contestedPreferredHusband.put(spouseId, bestNodeId);
            }
        }
    }

    /**
     * 计算血亲亲缘标签
     */
    private String bloodRelationLabel(Long aId, Long bId,
                                      Map<Long, List<Long>> parentIdsByChild) {
        int distance = cousinDistance(aId, bId, parentIdsByChild);
        // 无共同祖先（如娶/嫁进门一方与本支成员）时 cousinDistance 返回 Integer.MAX_VALUE，
        // 若不拦截会因 MAX_VALUE>=4 被误判为"远房表亲"，此处回落中性标签"血亲"
        if (distance == Integer.MAX_VALUE) {
            return "血亲";
        }
        if (distance == 2) {
            return "亲表兄妹";
        }
        if (distance == 3) {
            return "堂表兄妹";
        }
        if (distance >= 4) {
            return "远房表亲";
        }
        return "血亲";
    }

    /**
     * 计算共同祖先到两人的最大距离
     */
    private int cousinDistance(Long aId, Long bId,
                               Map<Long, List<Long>> parentIdsByChild) {
        Map<Long, Integer> aAncestors = ancestorDistances(aId, parentIdsByChild);
        Map<Long, Integer> bAncestors = ancestorDistances(bId, parentIdsByChild);
        int best = Integer.MAX_VALUE;
        for (Map.Entry<Long, Integer> entry : aAncestors.entrySet()) {
            Integer bDist = bAncestors.get(entry.getKey());
            if (bDist != null) {
                best = Math.min(best, Math.max(entry.getValue(), bDist));
            }
        }
        return best;
    }

    /**
     * BFS 向上追溯祖先，记录每个祖先的距离
     */
    private Map<Long, Integer> ancestorDistances(Long startId,
                                                 Map<Long, List<Long>> parentIdsByChild) {
        Map<Long, Integer> distances = new HashMap<>();
        Deque<Long> queue = new ArrayDeque<>();
        distances.put(startId, 0);
        queue.add(startId);
        while (!queue.isEmpty()) {
            Long current = queue.poll();
            int currentDist = distances.get(current);
            for (Long parentId
                    : parentIdsByChild.getOrDefault(current, List.of())) {
                if (!distances.containsKey(parentId)) {
                    distances.put(parentId, currentDist + 1);
                    queue.add(parentId);
                }
            }
        }
        return distances;
    }

    /**
     * 将领域节点转换为树形视图对象
     */
    private TreeNodeVO toVO(FamilyNode node) {
        TreeNodeVO vo = new TreeNodeVO();
        vo.setId(node.getId());
        vo.setVersion(node.getVersion());
        vo.setName(node.getName());
        vo.setGender(node.getGender());
        vo.setBirthDate(node.getBirthDate() != null
                ? node.getBirthDate().toString() : null);
        vo.setLunarBirthYear(LunarSolarUtil.solarToLunarYear(node.getBirthDate()));
        vo.setDeathDate(node.getDeathDate() != null
                ? node.getDeathDate().toString() : null);
        vo.setGeneration(node.getGeneration());
        vo.setBirthOrder(node.getBirthOrder());
        vo.setColorLabel(node.getColorLabel());
        return vo;
    }

    /**
     * 建树过程的只读索引与遍历状态集合（一次建树共享一份，递归过程原地更新 visited 等可变集合）
     *
     * @param spouseRelByNode          节点到其配偶关系边的索引
     * @param childIdsByParent         父节点到子女ID列表的索引
     * @param parentIdsByChild         子女到父节点ID列表的索引
     * @param nodeMap                  节点ID到领域节点的索引
     * @param childIds                 有父边的节点ID集合，用于区分血亲配偶与入嫁配偶
     * @param visited                  已挂载节点ID集合，防止环与重复挂载
     * @param globalSatelliteSpouseIds 跨支已作为卫星配偶挂载的节点ID集合
     * @param contestedSpouseSet       存在改嫁/续弦争议的配偶节点ID集合
     * @param contestedPreferredHusband 争议配偶的优先挂载丈夫节点ID
     */
    private record TreeContext(Map<Long, List<FamilyRelation>> spouseRelByNode,
                               Map<Long, List<Long>> childIdsByParent,
                               Map<Long, List<Long>> parentIdsByChild,
                               Map<Long, FamilyNode> nodeMap,
                               Set<Long> childIds,
                               Set<Long> visited,
                               Set<Long> globalSatelliteSpouseIds,
                               Set<Long> contestedSpouseSet,
                               Map<Long, Long> contestedPreferredHusband) {
    }
}
