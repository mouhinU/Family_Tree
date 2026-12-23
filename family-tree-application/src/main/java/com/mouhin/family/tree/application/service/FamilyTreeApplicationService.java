package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.NodeDetailVO;
import com.mouhin.family.tree.common.dto.TreeNodeVO;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyNodeDetail;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.entity.FamilyTreeNode;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import com.mouhin.family.tree.domain.service.FamilyTreeDomainService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 族谱树形结构应用服务
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Service
public class FamilyTreeApplicationService {

    /**
     * Redis 缓存 Key 前缀
     * <p>
     * VO 结构变更时需同步升版本，避免旧结构的缓存树在新前端下缺字段渲染。
     */
    private static final String TREE_CACHE_KEY_PREFIX = "family:tree:v2:";

    /**
     * 树缓存过期时间：除写操作主动失效外的兜底，防止遗漏写路径导致长期脏读
     */
    private static final Duration TREE_CACHE_TTL = Duration.ofMinutes(10);

    private final FamilyNodeRepository familyNodeRepository;
    private final FamilyRelationRepository familyRelationRepository;
    private final FamilyTreeDomainService familyTreeDomainService;
    private final Counter treeBuildCounter;
    private final RedisTemplate<String, Object> redisTemplate;

    /**
     * 整棵族谱树缓存（key=familyId）。族谱为读多写少场景，命中时省去全表查询与建树。
     * 注意：缓存值为构建好的 VO 列表，读取方只可以序列化展示，不得修改其内容。
     *
     * @param familyNodeRepository     节点仓储
     * @param familyRelationRepository 关系仓储
     * @param familyTreeDomainService  树构建领域服务
     * @param meterRegistry            指标注册表
     * @param redisTemplate            Redis 模板（JSON 序列化）
     */
    public FamilyTreeApplicationService(FamilyNodeRepository familyNodeRepository,
                                        FamilyRelationRepository familyRelationRepository,
                                        FamilyTreeDomainService familyTreeDomainService,
                                        MeterRegistry meterRegistry,
                                        RedisTemplate<String, Object> redisTemplate) {
        this.familyNodeRepository = familyNodeRepository;
        this.familyRelationRepository = familyRelationRepository;
        this.familyTreeDomainService = familyTreeDomainService;
        this.redisTemplate = redisTemplate;
        this.treeBuildCounter = Counter.builder("family.tree.build")
                .description("族谱树构建次数")
                .tag("type", "full")
                .register(meterRegistry);
    }

    /**
     * 获取完整族谱树
     *
     * @param familyId 家族ID
     * @return 树形结构列表（可能有多个根节点）
     */
    @SuppressWarnings("unchecked")
    public List<TreeNodeVO> getFullTree(Long familyId) {
        String cacheKey = TREE_CACHE_KEY_PREFIX + familyId;
        Object cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached instanceof List) {
            return (List<TreeNodeVO>) cached;
        }

        treeBuildCounter.increment();
        List<FamilyNode> allNodes = familyNodeRepository.findByFamilyId(familyId);
        List<FamilyRelation> allRelations = familyRelationRepository.findByFamilyId(familyId);
        List<TreeNodeVO> tree = toTreeNodeVOs(familyTreeDomainService.buildTree(allNodes, allRelations));
        redisTemplate.opsForValue().set(cacheKey, tree, TREE_CACHE_TTL);
        return tree;
    }

    /**
     * 获取子树
     *
     * @param familyId 家族ID
     * @param nodeId   子树根节点ID
     * @return 子树结构
     */
    public TreeNodeVO getSubTree(Long familyId, Long nodeId) {
        FamilyNode node = familyNodeRepository.findById(nodeId);
        if (node == null || !Objects.equals(node.getFamilyId(), familyId)) {
            throw new BusinessException("节点不存在或无权操作");
        }

        List<FamilyNode> allNodes = familyNodeRepository.findByFamilyId(familyId);
        List<FamilyRelation> allRelations = familyRelationRepository.findByFamilyId(familyId);
        return toTreeNodeVO(familyTreeDomainService.buildSubTreeForNode(node, allNodes, allRelations));
    }

    /**
     * 获取单个节点的详情视图（含备注等实体扩展字段及全部配偶关系明细）。
     * <p>
     * 详情数据不再随整棵树返回，仅供详情弹窗按需查询；越权拦截在控制器层完成。
     *
     * @param familyId 家族ID
     * @param nodeId   节点ID
     * @return 节点详情视图对象
     */
    public NodeDetailVO getNodeDetail(Long familyId, Long nodeId) {
        FamilyNode node = familyNodeRepository.findById(nodeId);
        if (node == null || !Objects.equals(node.getFamilyId(), familyId)) {
            throw new BusinessException("节点不存在或无权操作");
        }
        List<FamilyNode> allNodes = familyNodeRepository.findByFamilyId(familyId);
        List<FamilyRelation> allRelations = familyRelationRepository.findByFamilyId(familyId);
        return toNodeDetailVO(familyTreeDomainService.buildNodeDetail(node, allNodes, allRelations));
    }

    /**
     * 领域树视图 → 响应 VO（递归）：字段一一对应，列表恒为非 null 空列表，与端口解耦前的响应 JSON 形态一致。
     */
    private List<TreeNodeVO> toTreeNodeVOs(List<FamilyTreeNode> nodes) {
        List<TreeNodeVO> result = new ArrayList<>(nodes.size());
        for (FamilyTreeNode node : nodes) {
            result.add(toTreeNodeVO(node));
        }
        return result;
    }

    private TreeNodeVO toTreeNodeVO(FamilyTreeNode node) {
        TreeNodeVO vo = new TreeNodeVO();
        vo.setId(node.getId());
        vo.setVersion(node.getVersion());
        vo.setName(node.getName());
        vo.setGender(node.getGender());
        vo.setBirthDate(node.getBirthDate());
        vo.setLunarBirthYear(node.getLunarBirthYear());
        vo.setDeathDate(node.getDeathDate());
        vo.setGeneration(node.getGeneration());
        vo.setColorLabel(node.getColorLabel());
        vo.setBirthOrder(node.getBirthOrder());
        vo.setRelationId(node.getRelationId());
        vo.setDivorced(node.getDivorced());
        vo.setSpouses(toTreeNodeVOs(node.getSpouses()));
        vo.setBloodSpouses(toTreeNodeVOs(node.getBloodSpouses()));
        vo.setFormerSpouses(toTreeNodeVOs(node.getFormerSpouses()));
        vo.setChildren(toTreeNodeVOs(node.getChildren()));
        return vo;
    }

    private NodeDetailVO toNodeDetailVO(FamilyNodeDetail detail) {
        NodeDetailVO vo = new NodeDetailVO();
        vo.setId(detail.getId());
        vo.setVersion(detail.getVersion());
        vo.setName(detail.getName());
        vo.setGender(detail.getGender());
        vo.setBirthDate(detail.getBirthDate());
        vo.setDeathDate(detail.getDeathDate());
        vo.setGeneration(detail.getGeneration());
        vo.setBirthOrder(detail.getBirthOrder());
        vo.setColorLabel(detail.getColorLabel());
        vo.setRemark(detail.getRemark());
        vo.setLunarBirthDate(detail.getLunarBirthDate());
        vo.setBirthCalendar(detail.getBirthCalendar());
        vo.setLunarDeathDate(detail.getLunarDeathDate());
        vo.setDeathCalendar(detail.getDeathCalendar());
        vo.setZi(detail.getZi());
        vo.setHao(detail.getHao());
        vo.setHui(detail.getHui());
        vo.setGraveLocation(detail.getGraveLocation());
        vo.setSpouseName(detail.getSpouseName());
        vo.setSpouseOriginFamily(detail.getSpouseOriginFamily());
        vo.setSpouses(toSpouseRelationVOs(detail.getSpouses()));
        vo.setBloodSpouses(toSpouseRelationVOs(detail.getBloodSpouses()));
        vo.setFormerSpouses(toSpouseRelationVOs(detail.getFormerSpouses()));
        return vo;
    }

    private List<NodeDetailVO.SpouseRelation> toSpouseRelationVOs(
            List<FamilyNodeDetail.SpouseRelation> rows) {
        List<NodeDetailVO.SpouseRelation> result = new ArrayList<>(rows.size());
        for (FamilyNodeDetail.SpouseRelation row : rows) {
            NodeDetailVO.SpouseRelation vo = new NodeDetailVO.SpouseRelation();
            vo.setNodeId(row.getNodeId());
            vo.setName(row.getName());
            vo.setRelationId(row.getRelationId());
            vo.setVersion(row.getVersion());
            vo.setDivorced(row.getDivorced());
            vo.setWidowed(row.getWidowed());
            vo.setMarriageDate(row.getMarriageDate());
            vo.setMarriageCalendar(row.getMarriageCalendar());
            vo.setDivorceDate(row.getDivorceDate());
            vo.setDivorceCalendar(row.getDivorceCalendar());
            vo.setBloodRelationLabel(row.getBloodRelationLabel());
            result.add(vo);
        }
        return result;
    }

    /**
     * 失效族谱树缓存。
     * 写路径多在事务内：延迟到提交后再失效，避免并发读在提交前用旧数据回填缓存。
     *
     * @param familyId 家族ID
     */
    public void evictFamilyTree(Long familyId) {
        if (familyId == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evictFamilyTreeNow(familyId);
                }
            });
        } else {
            evictFamilyTreeNow(familyId);
        }
    }

    /**
     * 立即失效族谱树缓存（不做事务延迟）。
     * <p>
     * 供事务提交后的监听器调用：此时事务同步仍处活跃状态，若再走
     * {@link #evictFamilyTree} 会注册一个永不触发的 afterCommit 回调，导致缓存漏清。
     *
     * @param familyId 家族ID
     */
    public void evictFamilyTreeNow(Long familyId) {
        if (familyId == null) {
            return;
        }
        redisTemplate.delete(TREE_CACHE_KEY_PREFIX + familyId);
    }
}
