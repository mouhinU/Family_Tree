package com.mouhin.family.tree.domain.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.entity.FamilySnapshot;
import com.mouhin.family.tree.domain.entity.NodeHistory;
import com.mouhin.family.tree.domain.entity.RelationHistory;
import com.mouhin.family.tree.domain.repository.HistoryRepository;
import com.mouhin.family.tree.domain.repository.SnapshotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 版本控制领域服务
 * <p>
 * 负责节点和关系的版本历史记录、差异对比、快照管理
 *
 * @author Family-Tree
 * @date 2026-08-28
 */
@Service
public class VersionControlDomainService {

    private static final Logger logger = LoggerFactory.getLogger(VersionControlDomainService.class);
    private static final JsonMapper objectMapper = JsonMapper.builder().build();

    /**
     * 历史操作类型：创建
     */
    private static final String OP_CREATE = "CREATE";
    /**
     * 历史操作类型：修改
     */
    private static final String OP_UPDATE = "UPDATE";
    /**
     * 历史操作类型：删除
     */
    private static final String OP_DELETE = "DELETE";
    /**
     * 历史操作类型：版本回滚（回滚自身也作为新版本入历史，因此可再次回滚）
     */
    private static final String OP_ROLLBACK = "ROLLBACK";

    private final HistoryRepository historyRepository;
    private final SnapshotRepository snapshotRepository;

    public VersionControlDomainService(HistoryRepository historyRepository,
                                       SnapshotRepository snapshotRepository) {
        this.historyRepository = historyRepository;
        this.snapshotRepository = snapshotRepository;
    }

    /**
     * 记录节点创建历史
     *
     * @param node        节点对象
     * @param operatorId  操作人ID
     * @param operatorName 操作人姓名
     * @param ipAddress   IP地址
     */
    public void recordNodeCreate(FamilyNode node, Long operatorId, String operatorName, String ipAddress) {
        NodeHistory history = buildNodeHistory(node,
                new VersionChange(OP_CREATE, null, toJson(node), "创建节点: " + node.getName()),
                operatorId, operatorName, ipAddress);
        historyRepository.saveNodeHistory(history);
    }

    /**
     * 记录节点更新历史
     *
     * @param oldNode     修改前的节点
     * @param newNode     修改后的节点
     * @param operatorId  操作人ID
     * @param operatorName 操作人姓名
     * @param ipAddress   IP地址
     */
    public void recordNodeUpdate(FamilyNode oldNode, FamilyNode newNode,
                                  Long operatorId, String operatorName, String ipAddress) {
        String changeSummary = generateNodeChangeSummary(oldNode, newNode);
        NodeHistory history = buildNodeHistory(oldNode,
                new VersionChange(OP_UPDATE, toJson(oldNode), toJson(newNode), changeSummary),
                operatorId, operatorName, ipAddress);
        historyRepository.saveNodeHistory(history);
    }

    /**
     * 记录节点删除历史
     *
     * @param node        被删除的节点
     * @param operatorId  操作人ID
     * @param operatorName 操作人姓名
     * @param ipAddress   IP地址
     */
    public void recordNodeDelete(FamilyNode node, Long operatorId, String operatorName, String ipAddress) {
        NodeHistory history = buildNodeHistory(node,
                new VersionChange(OP_DELETE, toJson(node), null, "删除节点: " + node.getName()),
                operatorId, operatorName, ipAddress);
        historyRepository.saveNodeHistory(history);
    }

    /**
     * 记录节点版本回滚历史
     * <p>
     * 回滚后的状态按新版本入历史，因此历史时间线上回滚本身也可再次被回滚。
     *
     * @param beforeNode   回滚前的节点
     * @param restoredNode 回滚后的节点
     * @param cmd          回滚命令：目标版本号与操作人上下文
     */
    public void recordNodeRollback(FamilyNode beforeNode, FamilyNode restoredNode, NodeRollbackCmd cmd) {
        NodeHistory history = buildNodeHistory(restoredNode,
                new VersionChange(OP_ROLLBACK, toJson(beforeNode), toJson(restoredNode),
                        "回滚到版本" + cmd.targetVersion() + "："
                                + generateNodeChangeSummary(beforeNode, restoredNode)),
                cmd.operatorId(), cmd.operatorName(), cmd.ipAddress());
        historyRepository.saveNodeHistory(history);
    }

    /**
     * 解析节点历史版本数据
     *
     * @param nodeData 版本快照JSON
     * @return 版本内容对应的节点对象
     */
    public FamilyNode parseNodeVersion(String nodeData) {
        if (nodeData == null || nodeData.isBlank()) {
            throw new BusinessException("版本数据为空，无法回滚");
        }
        try {
            return objectMapper.readValue(nodeData, FamilyNode.class);
        } catch (Exception e) {
            logger.error("节点版本数据解析失败", e);
            throw new BusinessException("版本数据无法解析，无法回滚");
        }
    }

    /**
     * 记录关系创建历史
     *
     * @param relation    关系对象
     * @param operatorId  操作人ID
     * @param operatorName 操作人姓名
     * @param ipAddress   IP地址
     */
    public void recordRelationCreate(FamilyRelation relation, Long operatorId, String operatorName, String ipAddress) {
        RelationHistory history = buildRelationHistory(relation,
                new VersionChange(OP_CREATE, null, toJson(relation), "创建关系"),
                operatorId, operatorName, ipAddress);
        historyRepository.saveRelationHistory(history);
    }

    /**
     * 记录关系更新历史
     *
     * @param oldRelation 修改前的关系
     * @param newRelation 修改后的关系
     * @param operatorId  操作人ID
     * @param operatorName 操作人姓名
     * @param ipAddress   IP地址
     */
    public void recordRelationUpdate(FamilyRelation oldRelation, FamilyRelation newRelation,
                                      Long operatorId, String operatorName, String ipAddress) {
        String changeSummary = generateRelationChangeSummary(oldRelation, newRelation);
        RelationHistory history = buildRelationHistory(oldRelation,
                new VersionChange(OP_UPDATE, toJson(oldRelation), toJson(newRelation), changeSummary),
                operatorId, operatorName, ipAddress);
        historyRepository.saveRelationHistory(history);
    }

    /**
     * 记录关系删除历史
     *
     * @param relation    被删除的关系
     * @param operatorId  操作人ID
     * @param operatorName 操作人姓名
     * @param ipAddress   IP地址
     */
    public void recordRelationDelete(FamilyRelation relation, Long operatorId, String operatorName, String ipAddress) {
        RelationHistory history = buildRelationHistory(relation,
                new VersionChange(OP_DELETE, toJson(relation), null, "删除关系"),
                operatorId, operatorName, ipAddress);
        historyRepository.saveRelationHistory(history);
    }

    /**
     * 生成节点变更摘要
     */
    private String generateNodeChangeSummary(FamilyNode oldNode, FamilyNode newNode) {
        List<String> changes = new ArrayList<>();

        if (!Objects.equals(oldNode.getName(), newNode.getName())) {
            changes.add("姓名: " + oldNode.getName() + " → " + newNode.getName());
        }
        if (!Objects.equals(oldNode.getGender(), newNode.getGender())) {
            changes.add("性别变更");
        }
        if (!Objects.equals(oldNode.getBirthDate(), newNode.getBirthDate())) {
            changes.add("出生日期变更");
        }
        if (!Objects.equals(oldNode.getDeathDate(), newNode.getDeathDate())) {
            changes.add("去世日期变更");
        }
        if (!Objects.equals(oldNode.getGeneration(), newNode.getGeneration())) {
            changes.add("世代变更: " + oldNode.getGeneration() + " → " + newNode.getGeneration());
        }
        if (!Objects.equals(oldNode.getColorLabel(), newNode.getColorLabel())) {
            changes.add("颜色标签变更");
        }

        return changes.isEmpty() ? "更新节点信息" : String.join("; ", changes);
    }

    /**
     * 生成关系变更摘要
     */
    private String generateRelationChangeSummary(FamilyRelation oldRelation, FamilyRelation newRelation) {
        List<String> changes = new ArrayList<>();

        if (!Objects.equals(oldRelation.getRelationType(), newRelation.getRelationType())) {
            changes.add("关系类型变更");
        }
        if (!Objects.equals(oldRelation.getMarriageDate(), newRelation.getMarriageDate())) {
            changes.add("结婚日期变更");
        }
        if (!Objects.equals(oldRelation.getDivorceDate(), newRelation.getDivorceDate())) {
            changes.add("离婚日期变更");
        }
        if (!Objects.equals(oldRelation.getDivorced(), newRelation.getDivorced())) {
            changes.add("离婚状态变更");
        }

        return changes.isEmpty() ? "更新关系信息" : String.join("; ", changes);
    }

    /**
     * 构建节点历史对象：归属取自节点本身，版本号按节点当前最大版本递增
     */
    private NodeHistory buildNodeHistory(FamilyNode target, VersionChange change,
                                          Long operatorId, String operatorName, String ipAddress) {
        NodeHistory history = new NodeHistory();
        history.setNodeId(target.getId());
        history.setFamilyId(target.getFamilyId());
        history.setOperationType(change.operationType());
        history.setOperatorId(operatorId);
        history.setOperatorName(operatorName);
        history.setBeforeData(change.beforeData());
        history.setAfterData(change.afterData());
        history.setChangeSummary(change.changeSummary());
        history.setIpAddress(ipAddress);
        history.setVersionNumber(historyRepository.getNextNodeVersion(target.getId()));
        return history;
    }

    /**
     * 构建关系历史对象：归属取自关系本身，版本号按关系当前最大版本递增
     */
    private RelationHistory buildRelationHistory(FamilyRelation target, VersionChange change,
                                                  Long operatorId, String operatorName, String ipAddress) {
        RelationHistory history = new RelationHistory();
        history.setRelationId(target.getId());
        history.setFamilyId(target.getFamilyId());
        history.setOperationType(change.operationType());
        history.setOperatorId(operatorId);
        history.setOperatorName(operatorName);
        history.setBeforeData(change.beforeData());
        history.setAfterData(change.afterData());
        history.setChangeSummary(change.changeSummary());
        history.setIpAddress(ipAddress);
        history.setVersionNumber(historyRepository.getNextRelationVersion(target.getId()));
        return history;
    }

    /**
     * 一次历史记录的变化内容（值对象：无标识、按值比较、不可变）
     *
     * @param operationType 历史操作类型
     * @param beforeData    变更前镜像JSON，创建时为 null
     * @param afterData     变更后镜像JSON，删除时为 null
     * @param changeSummary 变更摘要
     */
    private record VersionChange(String operationType, String beforeData,
                                 String afterData, String changeSummary) {
    }

    /**
     * 节点版本回滚命令（值对象）：目标版本与操作人上下文
     *
     * @param targetVersion 回滚来源的版本号
     * @param operatorId    操作人ID
     * @param operatorName  操作人姓名
     * @param ipAddress     IP地址
     */
    public record NodeRollbackCmd(int targetVersion, Long operatorId, String operatorName, String ipAddress) {
    }

    /**
     * 计算两个版本之间的差异
     *
     * @param version1 版本1的JSON数据
     * @param version2 版本2的JSON数据
     * @return 字段差异列表，按字段名升序，每项含变更前后取值
     */
    public List<VersionDiff> compareVersions(String version1, String version2) {
        List<VersionDiff> differences = new ArrayList<>();

        try {
            JsonNode node1 = objectMapper.readTree(version1);
            JsonNode node2 = objectMapper.readTree(version2);

            // 遍历所有字段（Jackson 3 使用 properties() 替代 fieldNames()），排序保证结果稳定
            Set<String> allFields = new TreeSet<>();
            node1.properties().forEach(entry -> allFields.add(entry.getKey()));
            node2.properties().forEach(entry -> allFields.add(entry.getKey()));

            for (String field : allFields) {
                JsonNode value1 = node1.get(field);
                JsonNode value2 = node2.get(field);

                if (!Objects.equals(value1, value2)) {
                    differences.add(new VersionDiff(field,
                            value1 == null ? null : value1.asText(),
                            value2 == null ? null : value2.asText()));
                }
            }
        } catch (Exception e) {
            logger.error("版本对比失败", e);
            throw new BusinessException("版本对比失败: " + e.getMessage());
        }

        return differences;
    }

    /**
     * 单个字段的版本差异（值对象：无标识、按值比较、不可变）
     *
     * @param field  字段名
     * @param before 变更前的文本值，字段缺失时为 null
     * @param after  变更后的文本值，字段缺失时为 null
     */
    public record VersionDiff(String field, String before, String after) {
    }

    /**
     * 创建家族快照
     *
     * @param meta      快照元信息（家族、名称、描述与创建人）
     * @param nodes     所有节点列表
     * @param relations 所有关系列表
     * @return 创建的快照
     */
    public FamilySnapshot createSnapshot(SnapshotMeta meta,
                                          List<FamilyNode> nodes, List<FamilyRelation> relations) {
        FamilySnapshot snapshot = new FamilySnapshot();
        snapshot.setFamilyId(meta.familyId());
        snapshot.setSnapshotName(meta.snapshotName());
        snapshot.setDescription(meta.description());
        snapshot.setCreatorId(meta.creatorId());
        snapshot.setCreatorName(meta.creatorName());
        snapshot.setNodeCount(nodes.size());
        snapshot.setRelationCount(relations.size());

        // 序列化快照数据
        try {
            Map<String, Object> snapshotData = new HashMap<>();
            snapshotData.put("nodes", nodes);
            snapshotData.put("relations", relations);
            snapshot.setSnapshotData(objectMapper.writeValueAsString(snapshotData));
        } catch (Exception e) {
            logger.error("序列化快照数据失败", e);
            throw new BusinessException("创建快照失败: " + e.getMessage());
        }

        return snapshotRepository.save(snapshot);
    }

    /**
     * 快照元信息（值对象）：创建一条快照所需的标识性描述，不含被快照的数据本身
     *
     * @param familyId     家族ID
     * @param snapshotName 快照名称
     * @param description  快照描述
     * @param creatorId    创建人ID
     * @param creatorName  创建人姓名
     */
    public record SnapshotMeta(Long familyId, String snapshotName, String description,
                               Long creatorId, String creatorName) {
    }

    /**
     * 将对象转换为JSON字符串
     */
    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            logger.warn("对象序列化失败", e);
            return null;
        }
    }
}
