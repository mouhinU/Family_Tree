package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.ColorUpdateDTO;
import com.mouhin.family.tree.common.dto.FamilyNodeDTO;
import com.mouhin.family.tree.common.dto.OperatorContextDTO;
import com.mouhin.family.tree.common.dto.NodeCreateDTO;
import com.mouhin.family.tree.common.enums.BirthCalendarEnum;
import com.mouhin.family.tree.common.enums.ColorLabelEnum;
import com.mouhin.family.tree.common.enums.RelationTypeEnum;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.common.exception.ConflictException;
import com.mouhin.family.tree.common.util.LunarSolarUtil;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.repository.CrossFamilyLinkRepository;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import com.mouhin.family.tree.domain.event.FamilyTreeUpdatedEvent;
import com.mouhin.family.tree.domain.event.NodeColorUpdatedEvent;
import com.mouhin.family.tree.domain.event.NodeCreatedEvent;
import com.mouhin.family.tree.domain.event.NodeDeletedEvent;
import com.mouhin.family.tree.domain.event.NodeUpdatedEvent;
import com.mouhin.family.tree.domain.service.FamilyNodeDomainService;
import com.mouhin.family.tree.domain.service.RelationValidationDomainService;
import com.mouhin.family.tree.domain.service.VersionControlDomainService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 族谱节点应用服务
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Slf4j
@Service
public class FamilyNodeApplicationService {

    private final FamilyNodeRepository familyNodeRepository;
    private final FamilyRelationRepository familyRelationRepository;
    private final RelationValidationDomainService relationValidationDomainService;
    private final FamilyNodeDomainService familyNodeDomainService;
    private final FamilyTreeApplicationService familyTreeApplicationService;
    private final ApplicationEventPublisher eventPublisher;
    private final VersionControlDomainService versionControlDomainService;
    private final TimelineApplicationService timelineApplicationService;
    private final FamilyUserNodeApplicationService familyUserNodeApplicationService;
    private final FamilyNodeVisibilityApplicationService visibilityService;
    private final FamilySettingApplicationService settingService;
    private final GenerationRepairApplicationService generationRepairService;
    private final CrossFamilyLinkRepository crossFamilyLinkRepository;

    public FamilyNodeApplicationService(FamilyNodeRepository familyNodeRepository,
                                        FamilyRelationRepository familyRelationRepository,
                                        RelationValidationDomainService relationValidationDomainService,
                                        FamilyNodeDomainService familyNodeDomainService,
                                        FamilyTreeApplicationService familyTreeApplicationService,
                                        ApplicationEventPublisher eventPublisher,
                                        VersionControlDomainService versionControlDomainService,
                                        TimelineApplicationService timelineApplicationService,
                                        FamilyUserNodeApplicationService familyUserNodeApplicationService,
                                        FamilyNodeVisibilityApplicationService visibilityService,
                                        FamilySettingApplicationService settingService,
                                        GenerationRepairApplicationService generationRepairService,
                                        CrossFamilyLinkRepository crossFamilyLinkRepository) {
        this.familyNodeRepository = familyNodeRepository;
        this.familyRelationRepository = familyRelationRepository;
        this.relationValidationDomainService = relationValidationDomainService;
        this.familyNodeDomainService = familyNodeDomainService;
        this.familyTreeApplicationService = familyTreeApplicationService;
        this.eventPublisher = eventPublisher;
        this.versionControlDomainService = versionControlDomainService;
        this.timelineApplicationService = timelineApplicationService;
        this.familyUserNodeApplicationService = familyUserNodeApplicationService;
        this.visibilityService = visibilityService;
        this.settingService = settingService;
        this.generationRepairService = generationRepairService;
        this.crossFamilyLinkRepository = crossFamilyLinkRepository;
    }

    /**
     * 创建族谱节点
     *
     * @param familyId  家族ID
     * @param userId    操作者用户ID
     * @param username  操作者姓名
     * @param ipAddress IP地址
     * @param dto       创建请求
     * @return 新节点ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createNode(Long familyId, Long userId, String username, String ipAddress,
                           NodeCreateDTO dto) {
        // 非管理员节点操作收口已上移至控制器端点 @RequireNodeAccess（以本次挂靠锚点裁决可见性）；
        // 此处仅保留家族归属校验（checkNodeBelongsToFamily），新节点建成后因血缘自动纳入操作者可见集合。
        validateCreateName(dto);
        settingService.assertNodeQuotaAvailable(familyId);

        FamilyNode node = newNode(familyId, userId, dto);
        resolveGeneration(familyId, dto, node);
        applyBirthOrder(familyId, dto, node);

        familyNodeRepository.save(node);
        log.info("Created family node id={} name={} for family={} by user={}",
                node.getId(), node.getName(), familyId, userId);

        linkCreatedNode(familyId, userId, dto, node);

        // 树结构已变更：未维护辈分的家族按树深度从根逐级重算世代，纠正锚点存量错误值
        generationRepairService.repairIfUnmanaged(familyId);

        // 树结构已变更，失效该家族的族谱树缓存（事务提交后生效）
        eventPublisher.publishEvent(NodeCreatedEvent.of(familyId, node.getId(), node.getName(),
                userId, username, ipAddress));
        eventPublisher.publishEvent(FamilyTreeUpdatedEvent.of(familyId));

        // 记录版本历史
        versionControlDomainService.recordNodeCreate(node, userId, username, ipAddress);

        // 记录时间线事件
        timelineApplicationService.recordBirthEvent(familyId, node.getId(), node.getName(),
                node.getBirthDate(), true);
        timelineApplicationService.recordDeathEvent(familyId, node.getId(), node.getName(),
                node.getDeathDate(), true);

        return node.getId();
    }

    /**
     * 校验创建请求的姓名必填与长度上限。
     */
    private void validateCreateName(NodeCreateDTO dto) {
        if (dto.getName() == null || dto.getName().isBlank()) {
            throw new BusinessException("节点名称不能为空");
        }
        if (dto.getName().trim().length() > FamilyTreeConsts.MAX_NAME_LENGTH) {
            throw new BusinessException("节点名称不能超过"
                    + FamilyTreeConsts.MAX_NAME_LENGTH + "个字符");
        }
    }

    /**
     * 由创建请求装配领域节点（含实体校验、颜色/农历/传统族谱字段回填）。
     */
    private FamilyNode newNode(Long familyId, Long userId, NodeCreateDTO dto) {
        FamilyNode node = new FamilyNode();
        node.setUserId(userId);
        node.setFamilyId(familyId);
        node.setName(dto.getName().trim());
        node.setGender(dto.getGender() != null ? dto.getGender() : 0);
        node.setBirthDate(parseDate(dto.getBirthDate()));
        node.setDeathDate(parseDate(dto.getDeathDate()));

        // 调用领域实体校验（包含性别、生卒日期、备注等校验）
        node.validateForCreate();

        if (dto.getColorLabel() != null) {
            ColorLabelEnum.validateCode(dto.getColorLabel());
            node.setColorLabel(dto.getColorLabel());
        } else {
            node.setColorLabel(ColorLabelEnum.DEFAULT.getCode());
        }
        node.setAvatar(dto.getAvatar());
        if (dto.getRemark() != null && dto.getRemark().length() > FamilyTreeConsts.MAX_REMARK_LENGTH) {
            throw new BusinessException("备注不能超过"
                    + FamilyTreeConsts.MAX_REMARK_LENGTH + "个字符");
        }
        node.setRemark(dto.getRemark());
        // 农历出生日期以阳历为唯一真值推导；阳历缺失时保留入参手填农历（兼容 AI/历史自由文本）
        node.setLunarBirthDate(node.getBirthDate() != null
                ? LunarSolarUtil.solarToLunar(node.getBirthDate())
                : dto.getLunarBirthDate());
        // 录入历法（1阳历 2阴历）仅在登记了阳历出生日期时记录，供详情弹窗决定出生两行先后
        BirthCalendarEnum.validateCode(dto.getBirthCalendar());
        node.setBirthCalendar(node.getBirthDate() != null ? dto.getBirthCalendar() : null);
        // 农历忌日与出生侧同构：有阳历真值即由阳历推导，缺失时保留手填串（兼容 AI/历史自由文本）
        node.setLunarDeathDate(node.getDeathDate() != null
                ? LunarSolarUtil.solarToLunar(node.getDeathDate())
                : dto.getLunarDeathDate());
        // 忌日录入历法决定该忌日逐年按阴历还是阳历重复，仅在登记了阳历去世日期时记录
        BirthCalendarEnum.validateCode(dto.getDeathCalendar());
        node.setDeathCalendar(node.getDeathDate() != null ? dto.getDeathCalendar() : null);
        node.setZi(dto.getZi());
        node.setHao(dto.getHao());
        node.setHui(dto.getHui());
        if (dto.getGraveLocation() != null) {
            node.setGraveLocation(dto.getGraveLocation());
        }
        node.setSpouseName(dto.getSpouseName());
        node.setSpouseOriginFamily(dto.getSpouseOriginFamily());
        node.setCreateTime(LocalDateTime.now());
        node.setUpdateTime(LocalDateTime.now());
        return node;
    }

    /**
     * 按挂靠锚点（父 / 子 / 配偶）计算新节点世代，并校验不超过最大层级。
     */
    private void resolveGeneration(Long familyId, NodeCreateDTO dto, FamilyNode node) {
        // 计算世代层级
        if (dto.getParentNodeId() != null) {
            FamilyNode parent = checkNodeBelongsToFamily(familyId, dto.getParentNodeId());
            node.setGeneration(parent.getGeneration() + 1);
        } else if (dto.getChildNodeId() != null) {
            FamilyNode child = checkNodeBelongsToFamily(familyId, dto.getChildNodeId());
            node.setGeneration(Math.max(child.getGeneration() - 1, 1));
        } else if (dto.getSpouseNodeId() != null) {
            FamilyNode spouse = checkNodeBelongsToFamily(familyId, dto.getSpouseNodeId());
            node.setGeneration(spouse.getGeneration());
        } else {
            node.setGeneration(FamilyTreeConsts.DEFAULT_GENERATION);
        }

        if (node.getGeneration() != null
                && node.getGeneration() > FamilyTreeConsts.MAX_GENERATION_DEPTH) {
            throw new BusinessException("世代层级不能超过"
                    + FamilyTreeConsts.MAX_GENERATION_DEPTH + "世");
        }
    }

    /**
     * 同胞排次：优先使用传入值；新增子节点且未传时自动追加为末位。
     */
    private void applyBirthOrder(Long familyId, NodeCreateDTO dto, FamilyNode node) {
        if (dto.getBirthOrder() != null) {
            if (dto.getBirthOrder() < 1) {
                throw new BusinessException("排次不能小于1");
            }
            node.setBirthOrder(dto.getBirthOrder());
        } else if (dto.getParentNodeId() != null) {
            node.setBirthOrder(countChildren(familyId, dto.getParentNodeId()) + 1);
        }
    }

    /**
     * 建立新节点与挂靠锚点之间的关系边（亲子 / 夫妻 / 新增父节点三种方向）。
     */
    private void linkCreatedNode(Long familyId, Long userId, NodeCreateDTO dto, FamilyNode node) {
        // 建立亲子关系
        if (dto.getParentNodeId() != null) {
            saveLinkRelation(familyId, userId, dto.getParentNodeId(), node.getId(),
                    RelationTypeEnum.PARENT_CHILD.getCode());
        }

        // 建立夫妻关系（需先校验：禁止自身、重复、直系血亲、同胞）
        if (dto.getSpouseNodeId() != null) {
            List<FamilyRelation> existingRelations = familyRelationRepository.findByNodeId(
                    familyId, node.getId());
            List<FamilyRelation> allRelations = familyRelationRepository.findByFamilyId(familyId);
            relationValidationDomainService.validateSpouseRelation(
                    familyId, dto.getSpouseNodeId(), node.getId(),
                    existingRelations, allRelations);
            saveLinkRelation(familyId, userId, dto.getSpouseNodeId(), node.getId(),
                    RelationTypeEnum.SPOUSE.getCode());
        }

        // 新增父节点：当前节点为父，childNodeId 为子
        if (dto.getChildNodeId() != null) {
            saveLinkRelation(familyId, userId, node.getId(), dto.getChildNodeId(),
                    RelationTypeEnum.PARENT_CHILD.getCode());
        }
    }

    /**
     * 装配并保存一条关系边（创建节点时的挂靠边统一走该入口）。
     */
    private void saveLinkRelation(Long familyId, Long userId, Long fromNodeId, Long toNodeId,
                                  Integer relationType) {
        FamilyRelation relation = new FamilyRelation();
        relation.setUserId(userId);
        relation.setFamilyId(familyId);
        relation.setFromNodeId(fromNodeId);
        relation.setToNodeId(toNodeId);
        relation.setRelationType(relationType);
        relation.setCreateTime(LocalDateTime.now());
        relation.setUpdateTime(LocalDateTime.now());
        familyRelationRepository.save(relation);
    }

    /**
     * 更新族谱节点
     *
     * @param familyId  家族ID
     * @param userId    操作者用户ID
     * @param username  操作者姓名
     * @param ipAddress IP地址
     * @param dto       更新请求
     * @return 更新后的节点数据，包含新版本号
     */
    @Transactional(rollbackFor = Exception.class)
    public FamilyNodeDTO updateNode(Long familyId, Long userId, String username, String ipAddress,
                                    FamilyNodeDTO dto) {
        if (dto.getVersion() == null) {
            throw new ConflictException(FamilyTreeConsts.OPTIMISTIC_LOCK_VERSION_REQUIRED_MESSAGE);
        }
        FamilyNode existing = checkNodeBelongsToFamily(familyId, dto.getId());
        existing.setVersion(dto.getVersion());

        // 保存修改前的快照用于版本记录
        FamilyNode beforeNode = existing.copy();

        applyProfileFields(familyId, existing, dto);
        applyTraditionalFields(existing, dto);
        applyDateFields(existing, dto);

        existing.setUpdateTime(LocalDateTime.now());
        if (familyNodeRepository.update(existing) == 0) {
            throw new ConflictException(FamilyTreeConsts.OPTIMISTIC_LOCK_CONFLICT_MESSAGE);
        }

        // 生卒日期顺序校验（取更新后的有效值）
        LocalDate effectiveBirth = existing.getBirthDate();
        LocalDate effectiveDeath = existing.getDeathDate();
        if (effectiveBirth != null && effectiveDeath != null
                && effectiveDeath.isBefore(effectiveBirth)) {
            throw new BusinessException("去世日期不能早于出生日期");
        }

        eventPublisher.publishEvent(FamilyTreeUpdatedEvent.of(familyId));
        eventPublisher.publishEvent(NodeUpdatedEvent.of(familyId, existing.getId(),
                existing.getName(), userId, username, ipAddress));

        // 记录版本历史
        versionControlDomainService.recordNodeUpdate(beforeNode, existing, userId, username, ipAddress);

        // 姓名变更时同步绑定该节点的用户昵称，保持账号与族谱一致
        if (!Objects.equals(beforeNode.getName(), existing.getName())) {
            familyUserNodeApplicationService.syncNicknameFromNode(
                    familyId, existing.getId(), existing.getName());
        }

        // 记录时间线事件（修改）
        timelineApplicationService.recordBirthEvent(familyId, existing.getId(), existing.getName(),
                existing.getBirthDate(), false);
        timelineApplicationService.recordDeathEvent(familyId, existing.getId(), existing.getName(),
                existing.getDeathDate(), false);
        return toDTO(existing);
    }

    /**
     * 回填可编辑的档案字段（姓名 / 性别 / 颜色 / 排次 / 世代 / 头像 / 备注），逐项校验取值范围。
     * 世代变更需级联同步后代，故该字段带家族上下文。
     */
    private void applyProfileFields(Long familyId, FamilyNode existing, FamilyNodeDTO dto) {
        if (dto.getName() != null && !dto.getName().isBlank()) {
            if (dto.getName().trim().length() > FamilyTreeConsts.MAX_NAME_LENGTH) {
                throw new BusinessException("节点名称不能超过" + FamilyTreeConsts.MAX_NAME_LENGTH + "个字符");
            }
            existing.setName(dto.getName().trim());
        }
        if (dto.getGender() != null) {
            if (dto.getGender() < 0 || dto.getGender() > 2) {
                throw new BusinessException("性别值无效，应为 0（未知）、1（男）或 2（女）");
            }
            existing.setGender(dto.getGender());
        }
        if (dto.getColorLabel() != null) {
            ColorLabelEnum.validateCode(dto.getColorLabel());
            existing.setColorLabel(dto.getColorLabel());
        }
        if (dto.getBirthOrder() != null) {
            if (dto.getBirthOrder() < 1) {
                throw new BusinessException("排次不能小于1");
            }
            existing.setBirthOrder(dto.getBirthOrder());
        }
        if (dto.getGeneration() != null) {
            boolean generationChanged = !dto.getGeneration().equals(existing.getGeneration());
            existing.setGeneration(dto.getGeneration());
            if (generationChanged) {
                syncGenerationCascade(familyId, existing.getId(), dto.getGeneration());
            }
        }
        if (dto.getAvatar() != null) {
            existing.setAvatar(dto.getAvatar());
        }
        if (dto.getRemark() != null) {
            if (dto.getRemark().length() > FamilyTreeConsts.MAX_REMARK_LENGTH) {
                throw new BusinessException("备注不能超过"
                        + FamilyTreeConsts.MAX_REMARK_LENGTH + "个字符");
            }
            existing.setRemark(dto.getRemark());
        }
    }

    /**
     * 回填传统族谱字段（字 / 字号 / 讳 / 墓地 / 外嫁记录），仅在传入非 null 时更新。
     */
    private void applyTraditionalFields(FamilyNode existing, FamilyNodeDTO dto) {
        // 传统族谱字段更新
        // 农历出生现由阳历推导（见 applyDateFields）；仅当本次未提交阳历出生日期时，
        // 才允许直接更新手填农历，兼容历史自由文本
        if (dto.getBirthDate() == null && dto.getLunarBirthDate() != null) {
            existing.setLunarBirthDate(dto.getLunarBirthDate());
        }
        if (dto.getDeathDate() == null && dto.getLunarDeathDate() != null) {
            existing.setLunarDeathDate(dto.getLunarDeathDate());
        }
        if (dto.getZi() != null) {
            existing.setZi(dto.getZi());
        }
        if (dto.getHao() != null) {
            existing.setHao(dto.getHao());
        }
        if (dto.getHui() != null) {
            existing.setHui(dto.getHui());
        }
        if (dto.getGraveLocation() != null) {
            existing.setGraveLocation(dto.getGraveLocation());
        }
        if (dto.getSpouseName() != null) {
            existing.setSpouseName(dto.getSpouseName());
        }
        if (dto.getSpouseOriginFamily() != null) {
            existing.setSpouseOriginFamily(dto.getSpouseOriginFamily());
        }
    }

    /**
     * 处理生卒日期：空串表示显式清除；提交阳历出生日期时农历一律重算。
     */
    private void applyDateFields(FamilyNode existing, FamilyNodeDTO dto) {
        // 日期字段需支持显式清除（传空字符串表示清空）
        if (dto.getBirthDate() != null) {
            LocalDate newBirth = dto.getBirthDate().isBlank() ? null : parseDate(dto.getBirthDate());
            existing.setBirthDate(newBirth);
            // 阳历为唯一真值：提交阳历时农历一律重算（清空阳历则清空农历）
            existing.setLunarBirthDate(LunarSolarUtil.solarToLunar(newBirth));
            // 录入历法随出生日期记录：清空出生日期同步清除；未提交历法字段时保留原值
            BirthCalendarEnum.validateCode(dto.getBirthCalendar());
            if (newBirth == null) {
                existing.setBirthCalendar(null);
            } else if (dto.getBirthCalendar() != null) {
                existing.setBirthCalendar(dto.getBirthCalendar());
            }
        }
        if (dto.getDeathDate() != null) {
            LocalDate newDeath = dto.getDeathDate().isBlank()
                    ? null : parseDate(dto.getDeathDate());
            existing.setDeathDate(newDeath);
            // 阳历为唯一真值：提交阳历时忌日农历一律重算（清空阳历则清空农历）
            existing.setLunarDeathDate(LunarSolarUtil.solarToLunar(newDeath));
            BirthCalendarEnum.validateCode(dto.getDeathCalendar());
            if (newDeath == null) {
                existing.setDeathCalendar(null);
            } else if (dto.getDeathCalendar() != null) {
                existing.setDeathCalendar(dto.getDeathCalendar());
            }
        }
    }

    /**
     * 删除族谱节点
     *
     * @param familyId  家族ID
     * @param nodeId    节点ID
     * @param userId    操作者用户ID
     * @param username  操作者姓名
     * @param ipAddress IP地址
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteNode(Long familyId, Long nodeId, Long userId, String username, String ipAddress) {
        FamilyNode node = checkNodeBelongsToFamily(familyId, nodeId);

        // 真人标记为本人的节点禁止删除；仅自动账号绑定的节点回收账号后放行
        familyUserNodeApplicationService.prepareForNodeDeletion(familyId, nodeId);

        // 记录版本历史（在删除前记录）
        versionControlDomainService.recordNodeDelete(node, userId, username, ipAddress);

        familyRelationRepository.removeByNodeId(familyId, nodeId);
        // 跨族链接与族内关系同收口点级联清理（两端任一方向指向该节点的链一并删除）
        crossFamilyLinkRepository.removeByNodeId(nodeId);
        familyNodeRepository.removeById(nodeId);
        log.info("Deleted family node id={} for family={}", nodeId, familyId);

        // 结构变化可能使子树上提为新根：未维护辈分的家族重算世代（孤儿子树无父辈边，保留原世代作锚点）
        generationRepairService.repairIfUnmanaged(familyId);

        eventPublisher.publishEvent(FamilyTreeUpdatedEvent.of(familyId));
        eventPublisher.publishEvent(NodeDeletedEvent.of(familyId, nodeId, node.getName(),
                userId, username, ipAddress));

        // 清理时间线事件
        timelineApplicationService.removeNodeEvents(nodeId);
    }

    /**
     * 获取单个节点
     *
     * @param familyId 家族ID
     * @param nodeId   节点ID
     * @return 节点 DTO
     */
    public FamilyNodeDTO getNode(Long familyId, Long nodeId) {
        FamilyNode node = checkNodeBelongsToFamily(familyId, nodeId);
        return toDTO(node);
    }

    /**
     * 列出家族所有节点
     *
     * @param familyId 家族ID
     * @return 节点列表
     */
    public List<FamilyNodeDTO> listNodes(Long familyId) {
        List<FamilyNode> nodes = familyNodeRepository.findByFamilyId(familyId);
        return nodes.stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * 列出家族节点，并按操作者可见集合过滤（非管理员仅见直系血缘链及其配偶；管理员见全部）。
     *
     * @param familyId 家族ID
     * @param userId   操作者用户ID
     * @return 可见节点列表
     */
    public List<FamilyNodeDTO> listNodes(Long familyId, Long userId) {
        Set<Long> visible = visibilityService.resolveDetailVisibleNodeIds(familyId, userId);
        List<FamilyNode> nodes = familyNodeRepository.findByFamilyId(familyId);
        return nodes.stream()
                .filter(n -> visible == null || visible.contains(n.getId()))
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * 搜索节点，并按操作者可见集合过滤（非管理员的结果不会泄露范围外节点）。
     *
     * @param familyId 家族ID
     * @param userId   操作者用户ID
     * @param keyword  搜索关键词
     * @return 可见的匹配节点列表
     */
    public List<FamilyNodeDTO> searchNodes(Long familyId, Long userId, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        Set<Long> visible = visibilityService.resolveDetailVisibleNodeIds(familyId, userId);
        List<FamilyNode> nodes = familyNodeRepository.findByFamilyIdAndNameContaining(familyId, keyword.trim());
        return nodes.stream()
                .filter(n -> visible == null || visible.contains(n.getId()))
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * 批量更新节点颜色
     *
     * @param familyId 家族ID
     * @param dto      标色请求：节点ID列表与颜色标签
     * @param operator 操作人上下文（用户ID、姓名、来源IP）
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateColor(Long familyId, ColorUpdateDTO dto, OperatorContextDTO operator) {
        List<Long> nodeIds = dto.getNodeIds();
        String colorLabel = dto.getColorLabel();
        if (nodeIds == null || nodeIds.isEmpty()) {
            throw new BusinessException("节点ID列表不能为空");
        }
        ColorLabelEnum.validateCode(colorLabel);

        // 批量校验归属
        List<FamilyNode> nodes = familyNodeRepository.findByIds(nodeIds);
        long validCount = nodes.stream()
                .filter(n -> Objects.equals(n.getFamilyId(), familyId))
                .count();
        if (validCount != nodeIds.size()) {
            throw new BusinessException("节点不存在或无权操作");
        }

        familyNodeRepository.updateColorLabel(familyId, nodeIds, colorLabel);
        log.info("Updated colorLabel={} for {} nodes for family={}",
                colorLabel, nodeIds.size(), familyId);

        eventPublisher.publishEvent(FamilyTreeUpdatedEvent.of(familyId));
        eventPublisher.publishEvent(NodeColorUpdatedEvent.of(familyId, nodeIds.size(),
                colorLabel, operator.getUserId(), operator.getUsername(), operator.getIpAddress()));
    }

    /**
     * 世代变更后的联动同步：把配偶与全部后代的辈分对齐到目标世代
     * <p>
     * 供节点编辑与版本回滚共用，避免两处各写一份联动规则。
     *
     * @param familyId   家族ID
     * @param nodeId     起始节点ID
     * @param generation 目标世代
     */
    @Transactional(rollbackFor = Exception.class)
    public void syncGenerationCascade(Long familyId, Long nodeId, Integer generation) {
        syncSpouseGeneration(familyId, nodeId, generation);
        syncDescendantGenerations(familyId, nodeId, generation);
    }

    /**
     * 同步后代节点世代层级
     *
     * @param familyId   家族ID
     * @param nodeId     起始节点ID
     * @param generation 目标世代
     */
    @Transactional(rollbackFor = Exception.class)
    public void syncDescendantGenerations(Long familyId, Long nodeId, Integer generation) {
        List<FamilyNode> allNodes = familyNodeRepository.findByFamilyId(familyId);
        List<FamilyRelation> allRelations = familyRelationRepository.findByFamilyId(familyId);
        List<FamilyNode> updatedNodes = familyNodeDomainService.syncDescendantGenerations(
                nodeId, generation, allNodes, allRelations);
        for (FamilyNode node : updatedNodes) {
            if (familyNodeRepository.update(node) == 0) {
                throw new ConflictException(FamilyTreeConsts.OPTIMISTIC_LOCK_CONFLICT_MESSAGE);
            }
        }
        log.info("Synced descendant generations from node={} gen={} for family={} ({} nodes updated)",
                nodeId, generation, familyId, updatedNodes.size());

        eventPublisher.publishEvent(FamilyTreeUpdatedEvent.of(familyId));
    }

    /**
     * 将指定节点的所有配偶的辈分同步为与该节点一致
     */
    private void syncSpouseGeneration(Long familyId, Long nodeId, Integer generation) {
        List<FamilyRelation> spouseRelations = familyRelationRepository.findSpouseRelations(
                familyId, nodeId);
        for (FamilyRelation relation : spouseRelations) {
            Long spouseId = Objects.equals(relation.getFromNodeId(), nodeId)
                    ? relation.getToNodeId() : relation.getFromNodeId();
            FamilyNode spouse = familyNodeRepository.findById(spouseId);
            if (spouse != null && Objects.equals(spouse.getFamilyId(), familyId)) {
                spouse.setGeneration(generation);
                spouse.setUpdateTime(LocalDateTime.now());
                if (familyNodeRepository.update(spouse) == 0) {
                    throw new ConflictException(FamilyTreeConsts.OPTIMISTIC_LOCK_CONFLICT_MESSAGE);
                }
            }
        }
        if (!spouseRelations.isEmpty()) {
            log.info("Synced generation={} to {} spouse(s) of node={} for family={}",
                    generation, spouseRelations.size(), nodeId, familyId);
        }
    }

    /**
     * 校验节点存在且属于指定家族
     */
    private FamilyNode checkNodeBelongsToFamily(Long familyId, Long nodeId) {
        FamilyNode node = familyNodeRepository.findById(nodeId);
        if (node == null || !Objects.equals(node.getFamilyId(), familyId)) {
            throw new BusinessException("节点不存在或无权操作");
        }
        return node;
    }

    private int countChildren(Long familyId, Long parentNodeId) {
        return (int) familyRelationRepository.countChildren(familyId, parentNodeId);
    }

    private FamilyNodeDTO toDTO(FamilyNode entity) {
        FamilyNodeDTO dto = new FamilyNodeDTO();
        dto.setId(entity.getId());
        dto.setVersion(entity.getVersion());
        dto.setName(entity.getName());
        dto.setGender(entity.getGender());
        dto.setBirthDate(entity.getBirthDate() != null ? entity.getBirthDate().toString() : null);
        dto.setDeathDate(entity.getDeathDate() != null ? entity.getDeathDate().toString() : null);
        dto.setGeneration(entity.getGeneration());
        dto.setBirthOrder(entity.getBirthOrder());
        dto.setColorLabel(entity.getColorLabel());
        dto.setAvatar(entity.getAvatar());
        dto.setRemark(entity.getRemark());
        dto.setLunarBirthDate(entity.getLunarBirthDate());
        dto.setBirthCalendar(entity.getBirthCalendar());
        dto.setLunarDeathDate(entity.getLunarDeathDate());
        dto.setDeathCalendar(entity.getDeathCalendar());
        dto.setZi(entity.getZi());
        dto.setHao(entity.getHao());
        dto.setHui(entity.getHui());
        dto.setGraveLocation(entity.getGraveLocation());
        dto.setSpouseName(entity.getSpouseName());
        dto.setSpouseOriginFamily(entity.getSpouseOriginFamily());
        return dto;
    }

    private LocalDate parseDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(dateStr);
        } catch (Exception e) {
            throw new BusinessException("日期格式错误，应为 yyyy-MM-dd");
        }
    }
}
