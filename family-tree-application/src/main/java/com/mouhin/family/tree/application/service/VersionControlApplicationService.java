package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.OperatorContextDTO;
import com.mouhin.family.tree.common.dto.SnapshotCreateVO;
import com.mouhin.family.tree.common.dto.SnapshotPreviewVO;
import com.mouhin.family.tree.common.dto.SnapshotVO;
import com.mouhin.family.tree.common.dto.VersionDiffVO;
import com.mouhin.family.tree.common.dto.VersionHistoryPageVO;
import com.mouhin.family.tree.common.dto.VersionHistoryVO;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.common.exception.ConflictException;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.entity.FamilySnapshot;
import com.mouhin.family.tree.domain.entity.NodeHistory;
import com.mouhin.family.tree.domain.entity.RelationHistory;
import com.mouhin.family.tree.domain.event.FamilyTreeUpdatedEvent;
import com.mouhin.family.tree.domain.event.NodeUpdatedEvent;
import com.mouhin.family.tree.domain.event.OperationPerformedEvent;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import com.mouhin.family.tree.domain.repository.HistoryRepository;
import com.mouhin.family.tree.domain.repository.SnapshotRepository;
import com.mouhin.family.tree.domain.service.VersionControlDomainService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 版本控制应用服务
 * <p>
 * 提供节点和关系的历史查询、版本对比、快照管理等功能
 *
 * @author Family-Tree
 * @date 2026-08-28
 */
@Service
public class VersionControlApplicationService {

    private static final Logger logger = LoggerFactory.getLogger(VersionControlApplicationService.class);
    private static final JsonMapper objectMapper = JsonMapper.builder().build();
    /**
     * 关系历史两端可见性校验时单次扫描的历史记录条数上限
     */
    private static final int HISTORY_SCAN_LIMIT = 100;
    /**
     * 历史分页的默认每页大小（请求越界时收敛到该值）
     */
    private static final int DEFAULT_PAGE_SIZE = 20;

    /**
     * 操作日志类型：节点版本回滚
     */
    private static final String OP_VERSION_ROLLBACK = "VERSION_ROLLBACK";
    /**
     * 操作日志对象类型：族谱节点
     */
    private static final String TARGET_TYPE_NODE = "node";

    private final HistoryRepository historyRepository;
    private final SnapshotRepository snapshotRepository;
    private final FamilyNodeRepository familyNodeRepository;
    private final FamilyRelationRepository familyRelationRepository;
    private final VersionControlDomainService versionControlDomainService;
    private final FamilyNodeApplicationService familyNodeApplicationService;
    private final FamilyUserNodeApplicationService familyUserNodeApplicationService;
    private final FamilyNodeVisibilityApplicationService visibilityService;
    private final ApplicationEventPublisher eventPublisher;

    public VersionControlApplicationService(HistoryRepository historyRepository,
                                            SnapshotRepository snapshotRepository,
                                            FamilyNodeRepository familyNodeRepository,
                                            FamilyRelationRepository familyRelationRepository,
                                            VersionControlDomainService versionControlDomainService,
                                            FamilyNodeApplicationService familyNodeApplicationService,
                                            FamilyUserNodeApplicationService familyUserNodeApplicationService,
                                            FamilyNodeVisibilityApplicationService visibilityService,
                                            ApplicationEventPublisher eventPublisher) {
        this.historyRepository = historyRepository;
        this.snapshotRepository = snapshotRepository;
        this.familyNodeRepository = familyNodeRepository;
        this.familyRelationRepository = familyRelationRepository;
        this.versionControlDomainService = versionControlDomainService;
        this.familyNodeApplicationService = familyNodeApplicationService;
        this.familyUserNodeApplicationService = familyUserNodeApplicationService;
        this.visibilityService = visibilityService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 查询节点修改历史（分页）
     *
     * @param nodeId   节点ID
     * @param familyId 家族ID
     * @param page     页码（从1开始）
     * @param size     每页大小
     * @return 历史记录分页视图，page 与 size 原样回显
     */
    public VersionHistoryPageVO<VersionHistoryVO> getNodeHistory(Long nodeId, Long familyId, int page, int size) {
        int querySize = normalizePageSize(size);
        int offset = (normalizePage(page) - 1) * querySize;
        List<VersionHistoryVO> list = historyRepository
                .findNodeHistoryByNodeId(nodeId, familyId, offset, querySize)
                .stream().map(VersionControlApplicationService::toHistoryVO).toList();
        long total = historyRepository.countNodeHistoryByNodeId(nodeId, familyId);
        return new VersionHistoryPageVO<>(list, total, page, size);
    }

    /**
     * 查询关系修改历史（分页）
     *
     * @param relationId 关系ID
     * @param familyId   家族ID
     * @param page       页码（从1开始）
     * @param size       每页大小
     * @return 历史记录分页视图，page 与 size 原样回显
     */
    public VersionHistoryPageVO<VersionHistoryVO> getRelationHistory(Long relationId, Long familyId,
                                                                      int page, int size) {
        int querySize = normalizePageSize(size);
        int offset = (normalizePage(page) - 1) * querySize;
        List<VersionHistoryVO> list = historyRepository
                .findRelationHistoryByRelationId(relationId, familyId, offset, querySize)
                .stream().map(VersionControlApplicationService::toHistoryVO).toList();
        long total = historyRepository.countRelationHistoryByRelationId(relationId, familyId);
        return new VersionHistoryPageVO<>(list, total, page, size);
    }

    private static int normalizePage(int page) {
        return page < 1 ? 1 : page;
    }

    private static int normalizePageSize(int size) {
        return (size < 1 || size > HISTORY_SCAN_LIMIT) ? DEFAULT_PAGE_SIZE : size;
    }

    private static VersionHistoryVO toHistoryVO(NodeHistory history) {
        return new VersionHistoryVO(history.getOperationType(), history.getVersionNumber(),
                history.getChangeSummary(), history.getOperatorName(), history.getCreateTime(),
                history.getBeforeData(), history.getAfterData());
    }

    private static VersionHistoryVO toHistoryVO(RelationHistory history) {
        return new VersionHistoryVO(history.getOperationType(), history.getVersionNumber(),
                history.getChangeSummary(), history.getOperatorName(), history.getCreateTime(),
                history.getBeforeData(), history.getAfterData());
    }

    private static VersionDiffVO toDiffVO(VersionControlDomainService.VersionDiff diff) {
        return new VersionDiffVO(diff.field(), diff.before(), diff.after());
    }

    private static SnapshotVO toSnapshotVO(FamilySnapshot snapshot) {
        return new SnapshotVO(snapshot.getId(), snapshot.getSnapshotName(), snapshot.getDescription(),
                snapshot.getNodeCount(), snapshot.getRelationCount(), snapshot.getCreatorName(),
                snapshot.getCreateTime());
    }

    /**
     * 校验关系历史可见性：先按当前关系裁决家族归属与两端节点；关系已删除时从历史 JSON 恢复两端。
     *
     * @param relationId 关系ID
     * @param familyId   当前家族ID
     * @param userId     当前用户ID
     */
    public void assertRelationHistoryVisible(Long relationId, Long familyId, Long userId) {
        FamilyRelation relation = familyRelationRepository.findById(relationId);
        if (relation != null) {
            if (!Objects.equals(relation.getFamilyId(), familyId)) {
                throw new BusinessException("无权访问该版本数据");
            }
            visibilityService.assertDetailVisible(familyId, userId, relation.getFromNodeId());
            visibilityService.assertDetailVisible(familyId, userId, relation.getToNodeId());
            return;
        }
        long total = historyRepository.countRelationHistoryByRelationId(relationId, familyId);
        for (int offset = 0; offset < total; offset += HISTORY_SCAN_LIMIT) {
            List<RelationHistory> histories = historyRepository.findRelationHistoryByRelationId(
                    relationId, familyId, offset, HISTORY_SCAN_LIMIT);
            if (histories.isEmpty()) {
                throw new BusinessException("版本数据不完整，无法访问");
            }
            for (RelationHistory history : histories) {
                if (!Objects.equals(history.getFamilyId(), familyId)) {
                    throw new BusinessException("无权访问该版本数据");
                }
                String data = history.getAfterData() != null ? history.getAfterData() : history.getBeforeData();
                assertHistoryEndpointsVisible(data, familyId, userId);
            }
        }
        if (total == 0L) {
            throw new BusinessException("版本数据不存在");
        }
    }

    private void assertHistoryEndpointsVisible(String data, Long familyId, Long userId) {
        if (data == null || data.isBlank()) {
            throw new BusinessException("版本数据不完整，无法访问");
        }
        try {
            JsonNode json = objectMapper.readTree(data);
            JsonNode fromNode = json.get("fromNodeId");
            JsonNode toNode = json.get("toNodeId");
            if (fromNode == null || fromNode.isNull() || toNode == null || toNode.isNull()
                    || !fromNode.canConvertToLong() || !toNode.canConvertToLong()) {
                throw new BusinessException("版本数据不完整，无法访问");
            }
            visibilityService.assertDetailVisible(familyId, userId, fromNode.longValue());
            visibilityService.assertDetailVisible(familyId, userId, toNode.longValue());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("Failed to parse relation history endpoints: familyId={}", familyId, e);
            throw new BusinessException("版本数据无法解析，无法访问");
        }
    }

    /**
     * 对比节点两个版本的差异
     *
     * @param nodeId        节点ID
     * @param versionNumber1 版本号1
     * @param versionNumber2 版本号2
     * @return 字段差异列表，按字段名升序
     */
    public List<VersionDiffVO> compareNodeVersions(Long nodeId, Integer versionNumber1, Integer versionNumber2,
                                                     Long familyId) {
        NodeHistory history1 = historyRepository.findNodeHistoryByVersion(nodeId, versionNumber1);
        NodeHistory history2 = historyRepository.findNodeHistoryByVersion(nodeId, versionNumber2);

        if (history1 == null) {
            throw new BusinessException("版本" + versionNumber1 + "不存在");
        }
        if (history2 == null) {
            throw new BusinessException("版本" + versionNumber2 + "不存在");
        }
        if (!Objects.equals(history1.getFamilyId(), familyId) || !Objects.equals(history2.getFamilyId(), familyId)) {
            throw new BusinessException("无权访问该版本数据");
        }

        String beforeData = history1.getAfterData() != null ? history1.getAfterData() : history1.getBeforeData();
        String afterData = history2.getAfterData() != null ? history2.getAfterData() : history2.getBeforeData();

        if (beforeData == null || afterData == null) {
            throw new BusinessException("版本数据不完整，无法对比");
        }

        return versionControlDomainService.compareVersions(beforeData, afterData)
                .stream().map(VersionControlApplicationService::toDiffVO).toList();
    }

    /**
     * 对比关系两个版本的差异
     *
     * @param relationId    关系ID
     * @param versionNumber1 版本号1
     * @param versionNumber2 版本号2
     * @return 字段差异列表，按字段名升序
     */
    public List<VersionDiffVO> compareRelationVersions(Long relationId, Integer versionNumber1,
                                                        Integer versionNumber2, Long familyId, Long userId) {
        RelationHistory history1 = historyRepository.findRelationHistoryByVersion(relationId, versionNumber1);
        RelationHistory history2 = historyRepository.findRelationHistoryByVersion(relationId, versionNumber2);

        if (history1 == null) {
            throw new BusinessException("版本" + versionNumber1 + "不存在");
        }
        if (history2 == null) {
            throw new BusinessException("版本" + versionNumber2 + "不存在");
        }
        if (!Objects.equals(history1.getFamilyId(), familyId) || !Objects.equals(history2.getFamilyId(), familyId)) {
            throw new BusinessException("无权访问该版本数据");
        }

        String beforeData = history1.getAfterData() != null ? history1.getAfterData() : history1.getBeforeData();
        String afterData = history2.getAfterData() != null ? history2.getAfterData() : history2.getBeforeData();
        assertHistoryEndpointsVisible(beforeData, familyId, userId);
        assertHistoryEndpointsVisible(afterData, familyId, userId);

        if (beforeData == null || afterData == null) {
            throw new BusinessException("版本数据不完整，无法对比");
        }

        return versionControlDomainService.compareVersions(beforeData, afterData)
                .stream().map(VersionControlApplicationService::toDiffVO).toList();
    }

    /**
     * 回滚节点到指定版本
     * <p>
     * 以目标版本的人物内容覆盖当前节点并落库，同时按新版本写入一条 ROLLBACK 历史，
     * 使回滚本身也留在历史时间线上、可再次回滚。主键、家族归属与账号绑定保持不变；
     * 世代变化沿用节点编辑的配偶/后代联动，改名沿用绑定账号昵称同步。
     *
     * @param nodeId        节点ID
     * @param versionNumber 目标版本号
     * @param familyId      家族ID
     * @param operator      操作人上下文（用户ID、用户名与客户端IP）
     * @return 目标版本的节点数据（JSON字符串）
     */
    @Transactional(rollbackFor = Exception.class)
    public String rollbackNodeToVersion(Long nodeId, Integer versionNumber, Long familyId,
                                        OperatorContextDTO operator) {
        Long userId = operator.getUserId();
        String username = operator.getUsername();
        String ipAddress = operator.getIpAddress();
        NodeHistory history = historyRepository.findNodeHistoryByVersion(nodeId, versionNumber);
        if (history == null) {
            throw new BusinessException("版本" + versionNumber + "不存在");
        }
        if (!Objects.equals(history.getFamilyId(), familyId)) {
            throw new BusinessException("无权回滚该节点版本");
        }
        if (history.getAfterData() == null) {
            // 删除版本只留有删除前快照，回滚等价于重建节点，不在版本回滚的能力范围内
            throw new BusinessException("该版本为删除记录，无法回滚");
        }

        FamilyNode versionNode = versionControlDomainService.parseNodeVersion(history.getAfterData());
        FamilyNode existing = familyNodeRepository.findById(nodeId);
        if (existing == null || !Objects.equals(existing.getFamilyId(), familyId)) {
            throw new BusinessException("节点不存在，无法回滚");
        }

        FamilyNode beforeNode = existing.copy();
        existing.restoreContentFrom(versionNode);
        existing.validateForUpdate();
        existing.setUpdateTime(LocalDateTime.now());
        if (familyNodeRepository.update(existing) == 0) {
            throw new ConflictException(FamilyTreeConsts.OPTIMISTIC_LOCK_CONFLICT_MESSAGE);
        }

        if (!Objects.equals(beforeNode.getGeneration(), existing.getGeneration())) {
            familyNodeApplicationService.syncGenerationCascade(familyId, nodeId, existing.getGeneration());
        }

        eventPublisher.publishEvent(FamilyTreeUpdatedEvent.of(familyId));
        eventPublisher.publishEvent(NodeUpdatedEvent.of(familyId, nodeId, existing.getName(),
                userId, username, ipAddress));
        versionControlDomainService.recordNodeRollback(beforeNode, existing,
                new VersionControlDomainService.NodeRollbackCmd(versionNumber, userId, username, ipAddress));

        if (!Objects.equals(beforeNode.getName(), existing.getName())) {
            familyUserNodeApplicationService.syncNicknameFromNode(familyId, nodeId, existing.getName());
        }

        eventPublisher.publishEvent(OperationPerformedEvent.of(userId, username, OP_VERSION_ROLLBACK,
                "回滚节点到版本" + versionNumber, TARGET_TYPE_NODE, nodeId, familyId, ipAddress));
        return history.getAfterData();
    }

    /**
     * 创建家族快照
     *
     * @param familyId     家族ID
     * @param snapshotName 快照名称
     * @param description  快照描述
     * @param operator     操作人上下文（创建人ID、姓名与客户端IP）
     * @return 新建快照的ID与创建时间
     */
    @Transactional(rollbackFor = Exception.class)
    public SnapshotCreateVO createSnapshot(Long familyId, String snapshotName, String description,
                                            OperatorContextDTO operator) {
        // 获取家族所有节点和关系
        List<FamilyNode> nodes = familyNodeRepository.findByFamilyId(familyId);
        List<FamilyRelation> relations = familyRelationRepository.findByFamilyId(familyId);

        FamilySnapshot snapshot = versionControlDomainService.createSnapshot(
                new VersionControlDomainService.SnapshotMeta(familyId, snapshotName, description,
                        operator.getUserId(), operator.getUsername()),
                nodes,
                relations
        );

        eventPublisher.publishEvent(OperationPerformedEvent.of(operator.getUserId(), operator.getUsername(),
                "VERSION_SNAPSHOT",
                "创建家族快照: " + snapshotName, "snapshot", snapshot.getId(), familyId, operator.getIpAddress()));
        return new SnapshotCreateVO(snapshot.getId(), snapshot.getCreateTime());
    }

    /**
     * 列出家族的所有快照
     *
     * @param familyId 家族ID
     * @return 快照条目列表（不含快照正文）
     */
    public List<SnapshotVO> listSnapshots(Long familyId) {
        return snapshotRepository.findByFamilyId(familyId)
                .stream().map(VersionControlApplicationService::toSnapshotVO).toList();
    }

    /**
     * 根据ID查询快照详情（校验归属）
     *
     * @param snapshotId 快照ID
     * @param familyId   当前家族ID
     * @return 快照条目（不含快照正文）
     */
    public SnapshotVO getSnapshot(Long snapshotId, Long familyId) {
        return toSnapshotVO(loadOwnedSnapshot(snapshotId, familyId, "无权访问该快照"));
    }

    /**
     * 删除快照（校验归属后删除）
     *
     * @param snapshotId 快照ID
     * @param familyId   当前家族ID
     * @param userId     操作用户ID
     * @param username   操作用户名
     * @param ipAddress  客户端IP
     */
    public void deleteSnapshot(Long snapshotId, Long familyId, Long userId,
                               String username, String ipAddress) {
        FamilySnapshot snapshot = loadOwnedSnapshot(snapshotId, familyId, "无权删除该快照");
        snapshotRepository.removeById(snapshotId);

        eventPublisher.publishEvent(OperationPerformedEvent.of(userId, username, "VERSION_SNAPSHOT_DELETE",
                "删除家族快照: " + snapshot.getSnapshotName(), "snapshot", snapshotId, familyId, ipAddress));
    }

    /**
     * 预览快照恢复规模（校验归属）
     * <p>
     * 注意：此方法仅给出节点与关系数量供前端二次确认，实际恢复操作尚未提供接口
     *
     * @param snapshotId 快照ID
     * @param familyId   当前家族ID
     * @return 快照规模
     */
    public SnapshotPreviewVO previewSnapshot(Long snapshotId, Long familyId) {
        FamilySnapshot snapshot = loadOwnedSnapshot(snapshotId, familyId, "无权恢复该快照");
        return new SnapshotPreviewVO(snapshot.getNodeCount(), snapshot.getRelationCount());
    }

    private FamilySnapshot loadOwnedSnapshot(Long snapshotId, Long familyId, String forbiddenMessage) {
        FamilySnapshot snapshot = snapshotRepository.findById(snapshotId);
        if (snapshot == null) {
            throw new BusinessException("快照不存在");
        }
        if (!Objects.equals(snapshot.getFamilyId(), familyId)) {
            throw new BusinessException(forbiddenMessage);
        }
        return snapshot;
    }

    /**
     * 统计家族快照数量
     *
     * @param familyId 家族ID
     * @return 快照数量
     */
    public long countSnapshots(Long familyId) {
        return snapshotRepository.countByFamilyId(familyId);
    }
}
