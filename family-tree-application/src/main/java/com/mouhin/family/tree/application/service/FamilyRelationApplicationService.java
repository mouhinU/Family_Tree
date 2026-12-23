package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.FamilyRelationDTO;
import com.mouhin.family.tree.common.enums.BirthCalendarEnum;
import com.mouhin.family.tree.common.enums.RelationTypeEnum;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.common.exception.ConflictException;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.event.FamilyTreeUpdatedEvent;
import com.mouhin.family.tree.domain.event.RelationCreatedEvent;
import com.mouhin.family.tree.domain.event.RelationDeletedEvent;
import com.mouhin.family.tree.domain.event.RelationUpdatedEvent;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import com.mouhin.family.tree.domain.service.RelationValidationDomainService;
import com.mouhin.family.tree.domain.service.VersionControlDomainService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 族谱关系应用服务
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Slf4j
@Service
public class FamilyRelationApplicationService {

    private final FamilyRelationRepository familyRelationRepository;
    private final FamilyNodeRepository familyNodeRepository;
    private final RelationValidationDomainService relationValidationDomainService;
    private final FamilyNodeApplicationService familyNodeApplicationService;
    private final FamilyTreeApplicationService familyTreeApplicationService;
    private final ApplicationEventPublisher eventPublisher;
    private final VersionControlDomainService versionControlDomainService;
    private final TimelineApplicationService timelineApplicationService;
    private final FamilyNodeVisibilityApplicationService visibilityService;
    private final GenerationRepairApplicationService generationRepairService;

    public FamilyRelationApplicationService(FamilyRelationRepository familyRelationRepository,
                                            FamilyNodeRepository familyNodeRepository,
                                            RelationValidationDomainService relationValidationDomainService,
                                            FamilyNodeApplicationService familyNodeApplicationService,
                                            FamilyTreeApplicationService familyTreeApplicationService,
                                            ApplicationEventPublisher eventPublisher,
                                            VersionControlDomainService versionControlDomainService,
                                            TimelineApplicationService timelineApplicationService,
                                            FamilyNodeVisibilityApplicationService visibilityService,
                                            GenerationRepairApplicationService generationRepairService) {
        this.familyRelationRepository = familyRelationRepository;
        this.familyNodeRepository = familyNodeRepository;
        this.relationValidationDomainService = relationValidationDomainService;
        this.familyNodeApplicationService = familyNodeApplicationService;
        this.familyTreeApplicationService = familyTreeApplicationService;
        this.eventPublisher = eventPublisher;
        this.versionControlDomainService = versionControlDomainService;
        this.timelineApplicationService = timelineApplicationService;
        this.visibilityService = visibilityService;
        this.generationRepairService = generationRepairService;
    }

    /**
     * 创建关系
     *
     * @param familyId  家族ID
     * @param userId    操作者用户ID
     * @param username  操作者姓名
     * @param ipAddress IP地址
     * @param dto       关系数据
     * @return 新关系ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createRelation(Long familyId, Long userId, String username, String ipAddress,
                               FamilyRelationDTO dto) {
        checkNodesBelongToFamily(familyId, dto.getFromNodeId(), dto.getToNodeId());
        // 非管理员关系收口：关联的两端节点必须都在其直系可见集合内
        visibilityService.assertOperableNodes(familyId, userId, dto.getFromNodeId(), dto.getToNodeId());

        validateForCreate(familyId, dto);
        syncTypeSpecificGeneration(familyId, dto);

        FamilyRelation relation = newRelation(familyId, userId, dto);
        familyRelationRepository.save(relation);

        // 关系写入即结构变更：未维护辈分的家族按树深度从根逐级重算世代
        generationRepairService.repairIfUnmanaged(familyId);

        log.info("Created relation id={} type={} from={} to={} for family={} by user={}",
                relation.getId(), dto.getRelationType(),
                dto.getFromNodeId(), dto.getToNodeId(), familyId, userId);

        publishRelationCreated(familyId, relation, userId, username, ipAddress);

        return relation.getId();
    }

    /**
     * 创建关系前置校验：自环、配偶合法性、重复关系（含反向）与婚离日期顺序。
     */
    private void validateForCreate(Long familyId, FamilyRelationDTO dto) {
        // 自身校验：不允许自己与自己建立关系
        if (Objects.equals(dto.getFromNodeId(), dto.getToNodeId())) {
            throw new BusinessException("不能与自身建立关系");
        }

        if (Objects.equals(dto.getRelationType(), RelationTypeEnum.SPOUSE.getCode())) {
            List<FamilyRelation> existingRelations = familyRelationRepository.findByNodeId(
                    familyId, dto.getFromNodeId());
            List<FamilyRelation> allRelations = familyRelationRepository.findByFamilyId(familyId);
            relationValidationDomainService.validateSpouseRelation(
                    familyId, dto.getFromNodeId(), dto.getToNodeId(),
                    existingRelations, allRelations);
        }

        // 检查是否已存在相同关系（含反向，防止 A->B 与 B->A 同时存在）
        if (familyRelationRepository.existsRelation(
                familyId, dto.getFromNodeId(), dto.getToNodeId(), dto.getRelationType())) {
            throw new BusinessException("该关系已存在");
        }

        validateMarriageOrder(dto);
    }

    /**
     * 婚离日期顺序校验：离异日期不得早于结婚日期。
     */
    private static void validateMarriageOrder(FamilyRelationDTO dto) {
        if (dto.getMarriageDate() != null && dto.getDivorceDate() != null
                && dto.getDivorceDate().isBefore(dto.getMarriageDate())) {
            throw new BusinessException("离异日期不能早于结婚日期");
        }
    }

    /**
     * 按关系类型同步世代：亲子/过继需重算子女及其后代世代，夫妻需把两端对齐到同一世代。
     */
    private void syncTypeSpecificGeneration(Long familyId, FamilyRelationDTO dto) {
        // 亲子关系需更新子节点的 generation，并递归同步其后代
        if (Objects.equals(dto.getRelationType(), RelationTypeEnum.PARENT_CHILD.getCode())) {
            syncChildGeneration(familyId, dto.getFromNodeId(), dto.getToNodeId());
        }

        // 过继/收养关系：与亲子关系类似，更新养子女世代
        if (Objects.equals(dto.getRelationType(), RelationTypeEnum.ADOPTION.getCode())) {
            syncChildGeneration(familyId, dto.getFromNodeId(), dto.getToNodeId());
        }

        // 夫妻关系需同步双方世代
        if (Objects.equals(dto.getRelationType(), RelationTypeEnum.SPOUSE.getCode())) {
            FamilyNode fromNode = familyNodeRepository.findById(dto.getFromNodeId());
            FamilyNode toNode = familyNodeRepository.findById(dto.getToNodeId());
            if (fromNode != null && toNode != null
                    && !Objects.equals(fromNode.getGeneration(), toNode.getGeneration())) {
                toNode.setGeneration(fromNode.getGeneration());
                toNode.setUpdateTime(LocalDateTime.now());
                if (familyNodeRepository.update(toNode) == 0) {
                    throw new ConflictException(FamilyTreeConsts.OPTIMISTIC_LOCK_CONFLICT_MESSAGE);
                }
            }
        }
    }

    /**
     * 由请求装配待保存的关系实体。
     */
    private FamilyRelation newRelation(Long familyId, Long userId, FamilyRelationDTO dto) {
        FamilyRelation relation = new FamilyRelation();
        relation.setUserId(userId);
        relation.setFamilyId(familyId);
        relation.setFromNodeId(dto.getFromNodeId());
        relation.setToNodeId(dto.getToNodeId());
        relation.setRelationType(dto.getRelationType());
        relation.setMarriageDate(dto.getMarriageDate());
        // 录入历法仅在登记了对应阳历真值时记录，与 birth_calendar / death_calendar 同一口径
        BirthCalendarEnum.validateCode(dto.getMarriageCalendar());
        relation.setMarriageCalendar(
                dto.getMarriageDate() != null ? dto.getMarriageCalendar() : null);
        relation.setDivorceDate(dto.getDivorceDate());
        BirthCalendarEnum.validateCode(dto.getDivorceCalendar());
        relation.setDivorceCalendar(
                dto.getDivorceDate() != null ? dto.getDivorceCalendar() : null);
        relation.setMarriageOrder(dto.getMarriageOrder());
        relation.setEndType(dto.getEndType());
        relation.setCreateTime(LocalDateTime.now());
        relation.setUpdateTime(LocalDateTime.now());
        return relation;
    }

    /**
     * 发布关系创建设计事件、记录版本历史，夫妻关系另记时间线事件。
     */
    private void publishRelationCreated(Long familyId, FamilyRelation relation, Long userId,
                                        String username, String ipAddress) {
        eventPublisher.publishEvent(FamilyTreeUpdatedEvent.of(familyId));
        eventPublisher.publishEvent(RelationCreatedEvent.of(familyId, relation.getId(),
                relation.getRelationType(), findNodeName(relation.getFromNodeId()),
                findNodeName(relation.getToNodeId()), userId, username, ipAddress));

        // 记录版本历史
        versionControlDomainService.recordRelationCreate(relation, userId, username, ipAddress);

        // 记录时间线事件（仅夫妻关系且有结婚日期时）
        if (Objects.equals(relation.getRelationType(), RelationTypeEnum.SPOUSE.getCode())) {
            timelineApplicationService.recordMarriageEvent(relation,
                    findNodeName(relation.getFromNodeId()), findNodeName(relation.getToNodeId()), true);
        }
    }

    /**
     * 删除关系
     *
     * @param familyId   家族ID
     * @param relationId 关系ID
     * @param userId     操作者用户ID
     * @param username   操作者姓名
     * @param ipAddress  IP地址
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteRelation(Long familyId, Long relationId, Long userId, String username, String ipAddress) {
        FamilyRelation relation = familyRelationRepository.findById(relationId);
        if (relation == null || !Objects.equals(relation.getFamilyId(), familyId)) {
            throw new BusinessException("关系不存在或无权操作");
        }
        // 非管理员关系收口：该关系两端节点必须都在其直系可见集合内
        visibilityService.assertOperableNodes(familyId, userId,
                relation.getFromNodeId(), relation.getToNodeId());

        // 记录版本历史（在删除前记录）
        versionControlDomainService.recordRelationDelete(relation, userId, username, ipAddress);

        familyRelationRepository.removeById(relationId);
        log.info("Deleted relation id={} for family={}", relationId, familyId);

        // 断边即结构变更：未维护辈分的家族按新结构重算世代（受影响子树成为新种子，保留原世代作锚点）
        generationRepairService.repairIfUnmanaged(familyId);

        eventPublisher.publishEvent(FamilyTreeUpdatedEvent.of(familyId));
        eventPublisher.publishEvent(RelationDeletedEvent.of(familyId, relationId,
                relation.getRelationType(), findNodeName(relation.getFromNodeId()),
                findNodeName(relation.getToNodeId()), userId, username, ipAddress));

        // 清理时间线事件
        timelineApplicationService.removeRelationEvents(relationId);
    }

    /**
     * 更新关系
     *
     * @param familyId  家族ID
     * @param userId    操作者用户ID
     * @param username  操作者姓名
     * @param ipAddress IP地址
     * @param dto       关系数据
     * @return 更新后的关系数据，包含新版本号
     */
    @Transactional(rollbackFor = Exception.class)
    public FamilyRelationDTO updateRelation(Long familyId, Long userId, String username, String ipAddress,
                                            FamilyRelationDTO dto) {
        if (dto.getVersion() == null) {
            throw new ConflictException(FamilyTreeConsts.OPTIMISTIC_LOCK_VERSION_REQUIRED_MESSAGE);
        }
        FamilyRelation relation = familyRelationRepository.findById(dto.getId());
        if (relation == null || !Objects.equals(relation.getFamilyId(), familyId)) {
            throw new BusinessException("关系不存在或无权操作");
        }
        relation.setVersion(dto.getVersion());
        // 非管理员关系收口：被修改关系两端节点必须都在其直系可见集合内
        visibilityService.assertOperableNodes(familyId, userId,
                relation.getFromNodeId(), relation.getToNodeId());

        // 保存修改前的快照用于版本记录
        FamilyRelation beforeRelation = cloneRelation(relation);

        // 婚离日期顺序校验
        validateMarriageOrder(dto);

        applyEditableFields(relation, dto);
        relation.setUpdateTime(LocalDateTime.now());
        if (familyRelationRepository.update(relation) == 0) {
            throw new ConflictException(FamilyTreeConsts.OPTIMISTIC_LOCK_CONFLICT_MESSAGE);
        }

        log.info("Updated relation id={} divorced={} widowed={} for family={}",
                dto.getId(), dto.getDivorced(), dto.getWidowed(), familyId);

        eventPublisher.publishEvent(FamilyTreeUpdatedEvent.of(familyId));
        eventPublisher.publishEvent(RelationUpdatedEvent.of(familyId, relation.getId(),
                relation.getRelationType(), findNodeName(relation.getFromNodeId()),
                findNodeName(relation.getToNodeId()), userId, username, ipAddress));

        // 记录版本历史
        versionControlDomainService.recordRelationUpdate(beforeRelation, relation, userId, username, ipAddress);

        // 记录时间线事件（修改）
        if (Objects.equals(relation.getRelationType(), RelationTypeEnum.SPOUSE.getCode())) {
            timelineApplicationService.recordMarriageEvent(relation,
                    findNodeName(relation.getFromNodeId()), findNodeName(relation.getToNodeId()), false);
        }
        return toDTO(relation);
    }

    /**
     * 增量回填可编辑字段：仅在请求传入非 null 时覆盖，未提交的字段保持原值。
     */
    private void applyEditableFields(FamilyRelation relation, FamilyRelationDTO dto) {
        if (dto.getMarriageDate() != null) {
            relation.setMarriageDate(dto.getMarriageDate());
            BirthCalendarEnum.validateCode(dto.getMarriageCalendar());
            if (dto.getMarriageCalendar() != null) {
                relation.setMarriageCalendar(dto.getMarriageCalendar());
            }
        }
        if (dto.getDivorceDate() != null) {
            relation.setDivorceDate(dto.getDivorceDate());
            BirthCalendarEnum.validateCode(dto.getDivorceCalendar());
            if (dto.getDivorceCalendar() != null) {
                relation.setDivorceCalendar(dto.getDivorceCalendar());
            }
        }
        if (dto.getDivorced() != null) {
            relation.setDivorced(dto.getDivorced());
        }
        if (dto.getWidowed() != null) {
            relation.setWidowed(dto.getWidowed());
        }
        if (dto.getMarriageOrder() != null) {
            relation.setMarriageOrder(dto.getMarriageOrder());
        }
        if (dto.getEndType() != null) {
            relation.setEndType(dto.getEndType());
        }
    }

    /**
     * 列出节点的所有关系
     *
     * @param familyId 家族ID
     * @param nodeId   节点ID
     * @return 关系列表
     */
    public List<FamilyRelationDTO> listRelationsByNode(Long familyId, Long nodeId, Long userId) {
        visibilityService.assertOperableNode(familyId, userId, nodeId);
        List<FamilyRelation> relations = familyRelationRepository.findByNodeId(familyId, nodeId);
        return relations.stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * 列出家族所有关系
     *
     * @param familyId 家族ID
     * @return 关系列表
     */
    public List<FamilyRelationDTO> listAllRelations(Long familyId) {
        List<FamilyRelation> relations = familyRelationRepository.findByFamilyId(familyId);
        return relations.stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * 列出家族所有关系，并过滤到操作者可见集合（非管理员仅返回两端节点都在其直系可见集合内的关系；管理员返回全部）。
     *
     * @param familyId 家族ID
     * @param userId   操作者用户ID
     * @return 可见关系列表
     */
    public List<FamilyRelationDTO> listAllRelations(Long familyId, Long userId) {
        Set<Long> visible = visibilityService.resolveDetailVisibleNodeIds(familyId, userId);
        List<FamilyRelation> relations = familyRelationRepository.findByFamilyId(familyId);
        return relations.stream()
                .filter(r -> visible == null
                        || (visible.contains(r.getFromNodeId()) && visible.contains(r.getToNodeId())))
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * 同步子节点世代（亲子关系/收养关系创建时调用）
     */
    private void syncChildGeneration(Long familyId, Long fromNodeId, Long toNodeId) {
        FamilyNode parent = familyNodeRepository.findById(fromNodeId);
        FamilyNode child = familyNodeRepository.findById(toNodeId);
        if (parent != null && child != null) {
            int childGen = parent.getGeneration() + 1;
            child.setGeneration(childGen);
            child.setUpdateTime(LocalDateTime.now());
            if (familyNodeRepository.update(child) == 0) {
                throw new ConflictException(FamilyTreeConsts.OPTIMISTIC_LOCK_CONFLICT_MESSAGE);
            }
            familyNodeApplicationService.syncDescendantGenerations(
                    familyId, child.getId(), childGen);
        }
    }

    /**
     * 查找节点名称（不存在时返回占位描述，用于操作日志描述）
     *
     * @param nodeId 节点ID，可为 null
     * @return 节点名称，不存在时返回“未知节点”
     */
    private String findNodeName(Long nodeId) {
        if (nodeId == null) {
            return "未知节点";
        }
        FamilyNode node = familyNodeRepository.findById(nodeId);
        return node != null ? node.getName() : "未知节点";
    }

    /**
     * 浅拷贝关系（用于版本对比时保存修改前快照）
     */
    private FamilyRelation cloneRelation(FamilyRelation source) {
        FamilyRelation clone = new FamilyRelation();
        clone.setId(source.getId());
        clone.setUserId(source.getUserId());
        clone.setFamilyId(source.getFamilyId());
        clone.setFromNodeId(source.getFromNodeId());
        clone.setToNodeId(source.getToNodeId());
        clone.setRelationType(source.getRelationType());
        clone.setMarriageDate(source.getMarriageDate());
        clone.setMarriageCalendar(source.getMarriageCalendar());
        clone.setDivorceDate(source.getDivorceDate());
        clone.setDivorceCalendar(source.getDivorceCalendar());
        clone.setDivorced(source.getDivorced());
        clone.setWidowed(source.getWidowed());
        clone.setMarriageOrder(source.getMarriageOrder());
        clone.setEndType(source.getEndType());
        clone.setVersion(source.getVersion());
        clone.setCreateTime(source.getCreateTime());
        clone.setUpdateTime(source.getUpdateTime());
        return clone;
    }

    /**
     * 校验两个节点是否都属于指定家族
     */
    private void checkNodesBelongToFamily(Long familyId, Long fromNodeId, Long toNodeId) {
        FamilyNode fromNode = familyNodeRepository.findById(fromNodeId);
        FamilyNode toNode = familyNodeRepository.findById(toNodeId);
        if (fromNode == null || !Objects.equals(fromNode.getFamilyId(), familyId)) {
            throw new BusinessException("起始节点不存在或无权操作");
        }
        if (toNode == null || !Objects.equals(toNode.getFamilyId(), familyId)) {
            throw new BusinessException("目标节点不存在或无权操作");
        }
    }

    private FamilyRelationDTO toDTO(FamilyRelation entity) {
        FamilyRelationDTO dto = new FamilyRelationDTO();
        dto.setId(entity.getId());
        dto.setVersion(entity.getVersion());
        dto.setFromNodeId(entity.getFromNodeId());
        dto.setToNodeId(entity.getToNodeId());
        dto.setRelationType(entity.getRelationType());
        dto.setMarriageDate(entity.getMarriageDate());
        dto.setMarriageCalendar(entity.getMarriageCalendar());
        dto.setDivorceDate(entity.getDivorceDate());
        dto.setDivorceCalendar(entity.getDivorceCalendar());
        dto.setDivorced(entity.getDivorced());
        dto.setWidowed(entity.getWidowed());
        dto.setMarriageOrder(entity.getMarriageOrder());
        dto.setEndType(entity.getEndType());
        return dto;
    }
}
