package com.mouhin.family.tree.domain.service;

import com.mouhin.family.tree.common.util.LunarSolarUtil;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyNodeDetail;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.entity.FamilyTreeNode;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 族谱树构建领域服务。
 * <p>
 * 核心算法：从节点与关系构建族谱树形视图（领域视图对象 {@link FamilyTreeNode}），
 * 前端展示所需的树由应用层从该视图转换生成。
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
    public List<FamilyTreeNode> buildTree(List<FamilyNode> nodes,
                                      List<FamilyRelation> relations) {
        if (nodes.isEmpty()) {
            return new ArrayList<>();
        }

        TreeContext context = buildContext(nodes, relations);

        // 预标记所有配偶关系中的"被添加方"（toNodeId），这些节点不作为独立根
        Set<Long> spouseAttachedIds = relations.stream()
                .filter(FamilyRelation::isSpouse)
                .map(FamilyRelation::getToNodeId)
                .collect(Collectors.toSet());

        List<FamilyNode> roots = nodes.stream()
                .filter(n -> !context.childIds().contains(n.getId()))
                .filter(n -> !spouseAttachedIds.contains(n.getId()))
                .toList();

        List<FamilyTreeNode> tree = new ArrayList<>();
        for (FamilyNode root : roots) {
            if (context.visited().contains(root.getId())) {
                continue;
            }
            tree.add(buildSubTree(root, context));
        }

        return tree;
    }

    /**
     * 以指定节点为根构建子树
     *
     * @param rootNode     子树根节点
     * @param allNodes     家族所有节点
     * @param allRelations 家族所有关系
     * @return 子树形视图（领域对象，由应用层转成响应 VO）
     */
    public FamilyTreeNode buildSubTreeForNode(FamilyNode rootNode,
                                          List<FamilyNode> allNodes,
                                          List<FamilyRelation> allRelations) {
        return buildSubTree(rootNode, buildContext(allNodes, allRelations));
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
    public FamilyNodeDetail buildNodeDetail(FamilyNode node,
                                        List<FamilyNode> allNodes,
                                        List<FamilyRelation> allRelations) {
        TreeContext context = buildContext(allNodes, allRelations);
        // 所查看节点本身是否本支血亲（在亲子/过继链上）。仅当双方都是本支成员时，
        // 该配偶关系才是"血亲配偶·各留本支"（双血亲婚姻）；一方娶/嫁进门则为普通婚姻。
        boolean viewedNodeIsNative = context.childIds().contains(node.getId());

        FamilyNodeDetail detail = new FamilyNodeDetail();
        copyBaseFields(detail, node);

        for (FamilyRelation rel : context.spouseRelByNode().getOrDefault(node.getId(), List.of())) {
            Long spouseId = rel.getSpouseId(node.getId());
            FamilyNode spouseNode = context.nodeMap().get(spouseId);
            if (spouseNode == null) {
                continue;
            }
            FamilyNodeDetail.SpouseRelation row = toSpouseRow(rel, spouseNode);
            if (viewedNodeIsNative && context.childIds().contains(spouseId)) {
                row.setBloodRelationLabel(
                        bloodRelationLabel(node.getId(), spouseId, context.parentIdsByChild()));
                detail.getBloodSpouses().add(row);
            } else if (Boolean.TRUE.equals(row.getDivorced())) {
                // 离异（改嫁/再婚至他处）→ 前配偶；丧偶但未离异仍计入在婚组，由前端展示"丧偶"
                detail.getFormerSpouses().add(row);
            } else {
                detail.getSpouses().add(row);
            }
        }
        return detail;
    }

    /**
     * 构建一次建树/详情所需的只读索引与遍历状态（各入口共用，避免三份同构代码漂移）。
     *
     * @param allNodes     家族所有节点
     * @param allRelations 家族所有关系
     * @return 建树上下文
     */
    private TreeContext buildContext(List<FamilyNode> allNodes,
                                     List<FamilyRelation> allRelations) {
        Map<Long, FamilyNode> nodeMap = allNodes.stream()
                .collect(Collectors.toMap(FamilyNode::getId, n -> n, (a, b) -> a));

        // 预构建索引
        Map<Long, List<FamilyRelation>> spouseRelByNode = new HashMap<>();
        Map<Long, List<Long>> childIdsByParent = new HashMap<>();
        Map<Long, List<Long>> parentIdsByChild = new HashMap<>();
        buildRelationIndexes(allRelations, spouseRelByNode, childIdsByParent, parentIdsByChild);

        // 找出有父节点的节点（非根，含过继/收养）
        Set<Long> childIds = allRelations.stream()
                .filter(r -> r.isParentChild() || r.isAdoption())
                .map(FamilyRelation::getToNodeId)
                .collect(Collectors.toSet());

        // 预计算：改嫁/续弦配偶的卫星挂载优先级
        Set<Long> contestedSpouseSet = new HashSet<>();
        Map<Long, Long> contestedPreferredHusband = new HashMap<>();
        calculateContestedSpouses(spouseRelByNode, contestedSpouseSet, contestedPreferredHusband);

        return new TreeContext(spouseRelByNode, childIdsByParent, parentIdsByChild, nodeMap,
                childIds, new HashSet<>(), new HashSet<>(), contestedSpouseSet,
                contestedPreferredHusband);
    }

    /**
     * 回填详情的基础字段与扩展字段（纯字段搬运，不含配偶分组规则）。
     */
    private void copyBaseFields(FamilyNodeDetail detail, FamilyNode node) {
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
        detail.setDeathCalendar(node.getDeathCalendar());
        detail.setZi(node.getZi());
        detail.setHao(node.getHao());
        detail.setHui(node.getHui());
        detail.setGraveLocation(node.getGraveLocation());
        detail.setSpouseName(node.getSpouseName());
        detail.setSpouseOriginFamily(node.getSpouseOriginFamily());
    }

    /**
     * 由婚姻关系边与配偶节点生成详情配偶行；日期统一转为 ISO 文本，与树形视图口径一致。
     */
    private FamilyNodeDetail.SpouseRelation toSpouseRow(FamilyRelation rel, FamilyNode spouseNode) {
        FamilyNodeDetail.SpouseRelation row = new FamilyNodeDetail.SpouseRelation();
        row.setNodeId(spouseNode.getId());
        row.setName(spouseNode.getName());
        row.setRelationId(rel.getId());
        row.setVersion(rel.getVersion());
        row.setDivorced(isDivorced(rel));
        row.setWidowed(Boolean.TRUE.equals(rel.getWidowed()));
        row.setMarriageDate(rel.getMarriageDate() != null ? rel.getMarriageDate().toString() : null);
        row.setMarriageCalendar(rel.getMarriageCalendar());
        row.setDivorceDate(rel.getDivorceDate() != null ? rel.getDivorceDate().toString() : null);
        row.setDivorceCalendar(rel.getDivorceCalendar());
        return row;
    }

    /**
     * 构建子树（递归）
     */
    private FamilyTreeNode buildSubTree(FamilyNode node, TreeContext context) {
        if (context.visited().contains(node.getId())) {
            return toTreeNode(node);
        }
        context.visited().add(node.getId());

        FamilyTreeNode treeNode = toTreeNode(node);
        List<FamilyRelation> spouseRelations =
                context.spouseRelByNode().getOrDefault(node.getId(), List.of());
        Set<Long> satelliteSpouseIds = new HashSet<>();

        attachBloodSpouses(treeNode, node, spouseRelations, context);
        attachSatelliteSpouses(treeNode, node, spouseRelations, context, satelliteSpouseIds);
        attachFormerSpouses(treeNode, node, spouseRelations, context, satelliteSpouseIds);

        for (FamilyNode childNode : collectChildNodes(node, satelliteSpouseIds, context)) {
            treeNode.getChildren().add(buildSubTree(childNode, context));
        }

        return treeNode;
    }

    /**
     * 血亲配偶：双方均为族谱成员，各自保留本支，此处仅登记跨支引用。
     */
    private void attachBloodSpouses(FamilyTreeNode treeNode, FamilyNode node,
                                    List<FamilyRelation> spouseRelations, TreeContext context) {
        for (FamilyRelation rel : spouseRelations) {
            Long spouseId = rel.getSpouseId(node.getId());
            if (!context.childIds().contains(spouseId)) {
                continue;
            }
            FamilyNode spouseNode = context.nodeMap().get(spouseId);
            if (spouseNode == null) {
                continue;
            }
            FamilyTreeNode bloodRef = toTreeNode(spouseNode);
            bloodRef.setRelationId(rel.getId());
            bloodRef.setDivorced(isDivorced(rel));
            treeNode.getBloodSpouses().add(bloodRef);
        }
    }

    /**
     * 第一遍挂载：非本支且未离异（在婚 + 丧偶）的配偶作为卫星节点随本节点渲染，并写反向引用。
     */
    private void attachSatelliteSpouses(FamilyTreeNode treeNode, FamilyNode node,
                                        List<FamilyRelation> spouseRelations, TreeContext context,
                                        Set<Long> satelliteSpouseIds) {
        for (FamilyRelation rel : spouseRelations) {
            Long spouseId = rel.getSpouseId(node.getId());
            if (context.childIds().contains(spouseId) || isDivorced(rel)) {
                continue;
            }
            FamilyNode spouseNode = context.nodeMap().get(spouseId);
            if (spouseNode == null || context.visited().contains(spouseId)) {
                continue;
            }
            if (context.globalSatelliteSpouseIds().contains(spouseId)) {
                continue;
            }
            // 改嫁/续弦争议：只有优先丈夫才能挂载为卫星配偶
            if (context.contestedSpouseSet().contains(spouseId)
                    && !Objects.equals(
                    context.contestedPreferredHusband().get(spouseId), node.getId())) {
                continue;
            }
            context.visited().add(spouseId);
            satelliteSpouseIds.add(spouseId);
            context.globalSatelliteSpouseIds().add(spouseId);
            FamilyTreeNode satellite = toTreeNode(spouseNode);
            satellite.setRelationId(rel.getId());
            // 反向引用
            FamilyTreeNode reverseRef = toTreeNode(node);
            reverseRef.setRelationId(rel.getId());
            satellite.getSpouses().add(reverseRef);
            treeNode.getSpouses().add(satellite);
        }
    }

    /**
     * 第二遍挂载：离异/丧偶且未在本节点作卫星挂载的配偶进入前配偶引用组。
     */
    private void attachFormerSpouses(FamilyTreeNode treeNode, FamilyNode node,
                                     List<FamilyRelation> spouseRelations, TreeContext context,
                                     Set<Long> satelliteSpouseIds) {
        for (FamilyRelation rel : spouseRelations) {
            Long spouseId = rel.getSpouseId(node.getId());
            boolean divorced = isDivorced(rel);
            if (context.childIds().contains(spouseId) || satelliteSpouseIds.contains(spouseId)) {
                continue;
            }
            if (!divorced && !Boolean.TRUE.equals(rel.getWidowed())) {
                continue;
            }
            FamilyNode spouseNode = context.nodeMap().get(spouseId);
            if (spouseNode == null) {
                continue;
            }
            if (divorced && context.globalSatelliteSpouseIds().contains(spouseId)) {
                continue;
            }
            FamilyTreeNode former = toTreeNode(spouseNode);
            former.setRelationId(rel.getId());
            former.setDivorced(divorced);
            FamilyTreeNode reverseRef = toTreeNode(node);
            reverseRef.setRelationId(rel.getId());
            reverseRef.setDivorced(divorced);
            former.getSpouses().add(reverseRef);
            treeNode.getFormerSpouses().add(former);
        }
    }

    /**
     * 收集待递归的子节点：本节点与其卫星配偶的子女，按同胞排次（未设置者末位）排序。
     */
    private List<FamilyNode> collectChildNodes(FamilyNode node, Set<Long> satelliteSpouseIds,
                                               TreeContext context) {
        Set<Long> parentIds = new HashSet<>();
        parentIds.add(node.getId());
        parentIds.addAll(satelliteSpouseIds);

        List<Long> childrenIds = parentIds.stream()
                .flatMap(pid -> context.childIdsByParent().getOrDefault(pid, List.of()).stream())
                .distinct()
                .collect(Collectors.toList());

        return childrenIds.stream()
                .map(context.nodeMap()::get)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(FamilyNode::getBirthOrder,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
    }

    /**
     * 婚姻边是否已离异：显式标记离异，或记录了离异日期。
     */
    private static boolean isDivorced(FamilyRelation rel) {
        return Boolean.TRUE.equals(rel.getDivorced()) || rel.getDivorceDate() != null;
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
                if (isDivorced(rel)) {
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
     * 将领域节点转换为树形视图（仅搬运展示所需字段，不含挂载规则）
     */
    private FamilyTreeNode toTreeNode(FamilyNode node) {
        FamilyTreeNode treeNode = new FamilyTreeNode();
        treeNode.setId(node.getId());
        treeNode.setVersion(node.getVersion());
        treeNode.setName(node.getName());
        treeNode.setGender(node.getGender());
        treeNode.setBirthDate(node.getBirthDate() != null
                ? node.getBirthDate().toString() : null);
        treeNode.setLunarBirthYear(LunarSolarUtil.solarToLunarYear(node.getBirthDate()));
        treeNode.setDeathDate(node.getDeathDate() != null
                ? node.getDeathDate().toString() : null);
        treeNode.setGeneration(node.getGeneration());
        treeNode.setBirthOrder(node.getBirthOrder());
        treeNode.setColorLabel(node.getColorLabel());
        return treeNode;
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
