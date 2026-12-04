package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.FamilyCreateDTO;
import com.mouhin.family.tree.common.dto.FamilyInfoUpdateDTO;
import com.mouhin.family.tree.common.dto.FamilyDTO;
import com.mouhin.family.tree.common.dto.FamilyJoinDTO;
import com.mouhin.family.tree.common.dto.FamilyMemberDTO;
import com.mouhin.family.tree.common.dto.GenerationLayoutDTO;
import com.mouhin.family.tree.common.dto.OperatorContextDTO;
import com.mouhin.family.tree.common.dto.NodeCreateDTO;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.common.enums.FamilyMemberRoleEnum;
import com.mouhin.family.tree.common.enums.PlatformSettingKeyEnum;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.Family;
import com.mouhin.family.tree.domain.entity.FamilyMember;
import com.mouhin.family.tree.domain.entity.User;
import com.mouhin.family.tree.domain.event.FamilyCreatedEvent;
import com.mouhin.family.tree.domain.event.MemberJoinedEvent;
import com.mouhin.family.tree.domain.event.MemberRemovedEvent;
import com.mouhin.family.tree.domain.event.MemberRoleChangedEvent;
import com.mouhin.family.tree.domain.event.OperationPerformedEvent;
import com.mouhin.family.tree.domain.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 家族管理应用服务
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Service
public class FamilyApplicationService {

    private static final Logger logger = LoggerFactory.getLogger(FamilyApplicationService.class);

    /**
     * 邀请码字符集（去除易混淆字符 0/1/O/I/L）
     */
    private static final String INVITE_CODE_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    /**
     * 邀请码生成最大重试次数（防止极端情况下死循环）
     */
    private static final int INVITE_CODE_MAX_RETRIES = 10;

    private final FamilyRepository familyRepository;
    private final FamilyMemberRepository familyMemberRepository;
    private final FamilyNodeRepository familyNodeRepository;
    private final FamilyRelationRepository familyRelationRepository;
    private final FamilyGenerationRepository familyGenerationRepository;
    private final FamilyOfferingRepository familyOfferingRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final PlatformSettingApplicationService platformSettingService;
    private final FamilyNodeApplicationService familyNodeService;
    private final FamilyUserNodeApplicationService familyUserNodeService;
    private final SecureRandom secureRandom = new SecureRandom();

    public FamilyApplicationService(FamilyRepository familyRepository,
                                    FamilyMemberRepository familyMemberRepository,
                                    FamilyNodeRepository familyNodeRepository,
                                    FamilyRelationRepository familyRelationRepository,
                                    FamilyGenerationRepository familyGenerationRepository,
                                    FamilyOfferingRepository familyOfferingRepository,
                                    UserRepository userRepository,
                                    ApplicationEventPublisher eventPublisher,
                                    PlatformSettingApplicationService platformSettingService,
                                    FamilyNodeApplicationService familyNodeService,
                                    FamilyUserNodeApplicationService familyUserNodeService) {
        this.familyRepository = familyRepository;
        this.familyMemberRepository = familyMemberRepository;
        this.familyNodeRepository = familyNodeRepository;
        this.familyRelationRepository = familyRelationRepository;
        this.familyGenerationRepository = familyGenerationRepository;
        this.familyOfferingRepository = familyOfferingRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
        this.platformSettingService = platformSettingService;
        this.familyNodeService = familyNodeService;
        this.familyUserNodeService = familyUserNodeService;
    }

    /**
     * 创建家族
     *
     * @param userId    操作者用户ID
     * @param dto       创建请求（含选填的初始节点信息）
     * @param username  操作者姓名，用于节点操作日志
     * @param ipAddress 操作者IP，用于节点操作日志
     * @return 新家族ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createFamily(Long userId, FamilyCreateDTO dto, String username, String ipAddress) {
        platformSettingService.assertFamilyQuotaAvailable();
        if (dto.getName() == null || dto.getName().isBlank()) {
            throw new BusinessException("家族名称不能为空");
        }
        String familyName = dto.getName().trim();
        if (familyName.length() > 100) {
            throw new BusinessException("家族名称不能超过100个字符");
        }

        // 检查该账号归属的家族数是否已达平台上限（默认 2，即本家 + 配偶家族）
        List<FamilyMember> memberships = familyMemberRepository.findByUserId(userId);
        platformSettingService.assertUserFamilyQuotaAvailable(memberships.size());
        boolean firstFamily = memberships.isEmpty();

        // 创建家族
        Family family = new Family();
        family.setName(familyName);
        family.setInviteCode(generateUniqueInviteCode());
        family.setCreatorId(userId);
        family.setCreateTime(LocalDateTime.now());
        family.setUpdateTime(LocalDateTime.now());
        familyRepository.save(family);

        // 创建者成为族长
        FamilyMember member = new FamilyMember();
        member.setFamilyId(family.getId());
        member.setUserId(userId);
        member.setRole(FamilyMemberRoleEnum.OWNER.getCode());
        member.setJoinedTime(LocalDateTime.now());
        member.setCreateTime(LocalDateTime.now());
        member.setUpdateTime(LocalDateTime.now());
        familyMemberRepository.save(member);

        // 新家族成为当前家族，再建第二个家族时不会搬走已有家族的数据
        markCurrentFamily(userId, family.getId());

        // 仅首个家族迁移用户此前的散落数据；后续家族的数据留在原家族
        if (firstFamily) {
            migrateUserDataToFamily(userId, family.getId());
        }

        // 按填写的个人信息生成家族第一个族谱节点，并把创建者本人绑定到该节点
        createInitialNode(userId, username, ipAddress, family.getId(), dto);

        logger.info("Created family id={} name={} by user={}", family.getId(), familyName, userId);
        eventPublisher.publishEvent(FamilyCreatedEvent.of(family.getId(), userId, familyName));
        return family.getId();
    }

    /**
     * 按创建请求中的选填信息生成家族初始节点，并把创建者绑定到该节点。
     *
     * <p>初始节点不带始祖语义，只是本家族建成的第一个族谱节点，后续可自由挂父节点或子节点；
     * 未填写姓名时直接跳过，保持原有的空树行为。绑定在同一事务内完成，节点账号开通监听器
     * （事务提交后触发）检测到节点已绑定真人会跳过自动开号，避免族长一人两号。</p>
     *
     * @param userId    创建者用户ID
     * @param username  创建者姓名
     * @param ipAddress 创建者IP
     * @param familyId  新家族ID
     * @param dto       创建请求
     */
    private void createInitialNode(Long userId, String username, String ipAddress, Long familyId,
                                   FamilyCreateDTO dto) {
        String nodeName = dto.getInitialNodeName() == null ? null : dto.getInitialNodeName().trim();
        if (nodeName == null || nodeName.isEmpty()) {
            return;
        }
        NodeCreateDTO nodeDTO = new NodeCreateDTO();
        nodeDTO.setName(nodeName);
        nodeDTO.setGender(dto.getInitialNodeGender());
        nodeDTO.setBirthDate(dto.getInitialNodeBirthDate());
        nodeDTO.setBirthCalendar(dto.getInitialNodeBirthCalendar());
        Long nodeId = familyNodeService.createNode(familyId, userId, username, ipAddress, nodeDTO);
        familyUserNodeService.bindMyNode(familyId, userId, nodeId);
        logger.info("Created initial node id={} for family={} and bound to user={}", nodeId, familyId, userId);
    }

    /**
     * 加入家族
     *
     * @param userId 操作者用户ID
     * @param dto    加入请求（含邀请码）
     */
    @Transactional(rollbackFor = Exception.class)
    public void joinFamily(Long userId, FamilyJoinDTO dto) {
        platformSettingService.assertEnabled(PlatformSettingKeyEnum.INVITE_JOIN_ENABLED);
        if (dto.getInviteCode() == null || dto.getInviteCode().isBlank()) {
            throw new BusinessException("邀请码不能为空");
        }

        // 查找邀请码对应的家族（大小写不敏感）
        Family family = familyRepository.findByInviteCode(dto.getInviteCode().trim().toUpperCase());
        if (family == null) {
            throw new BusinessException("邀请码无效");
        }

        List<FamilyMember> memberships = familyMemberRepository.findByUserId(userId);
        boolean alreadyMember = memberships.stream()
                .anyMatch(item -> Objects.equals(item.getFamilyId(), family.getId()));
        if (alreadyMember) {
            throw new BusinessException("您已在该家族中");
        }

        // 该账号归属的家族数已达平台上限时不能再加入（默认 2，即本家 + 配偶家族）
        platformSettingService.assertUserFamilyQuotaAvailable(memberships.size());
        boolean firstFamily = memberships.isEmpty();

        // 检查成员数上限（平台配置 MAX_FAMILY_MEMBERS，未覆盖时代码默认口径不变）
        platformSettingService.assertMemberQuotaAvailable(family.getId());

        // 加入家族
        FamilyMember member = new FamilyMember();
        member.setFamilyId(family.getId());
        member.setUserId(userId);
        member.setRole(FamilyMemberRoleEnum.MEMBER.getCode());
        member.setJoinedTime(LocalDateTime.now());
        member.setCreateTime(LocalDateTime.now());
        member.setUpdateTime(LocalDateTime.now());
        familyMemberRepository.save(member);

        // 新家族成为当前家族，再 join 第二个家族时不会搬走已有家族的数据
        markCurrentFamily(userId, family.getId());

        // 仅首个家族迁移用户此前的散落数据；后续家族的数据留在原家族
        if (firstFamily) {
            migrateUserDataToFamily(userId, family.getId());
        }

        logger.info("User={} joined family id={} name={}", userId, family.getId(), family.getName());
        eventPublisher.publishEvent(MemberJoinedEvent.of(family.getId(), userId, null));
    }

    /**
     * 获取用户当前所属家族
     *
     * <p>多家族账号以 account.current_family_id 指向的家族为当前家族，该列为空或指向已不属于的
     * 家族时回退第一条成员记录，故单家族账号的行为与从前一致。</p>
     *
     * @param userId 用户ID
     * @return 家族信息，未加入返回 null
     */
    public FamilyDTO getCurrentFamily(Long userId) {
        List<FamilyMember> memberRecords = familyMemberRepository.findByUserId(userId);
        if (memberRecords.isEmpty()) {
            return null;
        }
        FamilyMember memberRecord = pickCurrentMember(userId, memberRecords);
        Family family = familyRepository.findById(memberRecord.getFamilyId());
        if (family == null) {
            return null;
        }
        return toDTO(family, memberRecord.getRole());
    }

    /**
     * 解析只读请求（如 {@code GET /api/auth/me}）应当绑定的家族。
     *
     * <p>会话里已有家族且成员关系仍在册时沿用该家族，只有会话家族缺失或已失效（被移出家族、
     * 家族记录不存在）时才回退账号的当前家族。无条件按 account.current_family_id 覆写，会把
     * 并发「切换家族」刚写入的新家族踩回旧值；放宽为仅纠偏失效会话后，只读请求不再需要占用
     * 会话写闸门也能保持会话一致。</p>
     *
     * @param sessionFamilyId 会话中的家族ID，可为空
     * @param userId          用户ID
     * @return 会话应绑定的家族信息，无可用家族时返回 null
     */
    public FamilyDTO resolveFamilyForSession(Long sessionFamilyId, Long userId) {
        if (sessionFamilyId != null && userId != null) {
            FamilyMember member = familyMemberRepository.findByFamilyIdAndUserId(sessionFamilyId, userId);
            Family sessionFamily = member == null ? null : familyRepository.findById(sessionFamilyId);
            if (sessionFamily != null) {
                return toDTO(sessionFamily, member.getRole());
            }
        }
        return getCurrentFamily(userId);
    }

    /**
     * 根据ID获取家族信息
     *
     * @param familyId 家族ID
     * @return 家族信息，不存在返回 null
     */
    public FamilyDTO getFamilyById(Long familyId) {
        Family family = familyRepository.findById(familyId);
        if (family == null) {
            return null;
        }
        return toDTO(family, null);
    }

    /**
     * 根据邀请码获取库内规范邀请码，供公开短链跳转使用。
     *
     * @param inviteCode 用户访问的邀请码，允许首尾空白和大小写差异
     * @return 库内邀请码；为空或不存在时返回 null
     */
    public String getCanonicalInviteCode(String inviteCode) {
        if (inviteCode == null || inviteCode.isBlank()) {
            return null;
        }
        Family family = familyRepository.findByInviteCode(inviteCode.trim().toUpperCase(Locale.ROOT));
        return family == null ? null : family.getInviteCode();
    }

    /**
     * 分页列出家族成员
     *
     * <p>先统计总数，为 0 直接返回空页；否则按页查询成员记录并批量补查用户昵称。
     * 分页按成员记录ID升序，保证翻页结果稳定不重复。</p>
     *
     * @param familyId 家族ID
     * @param page     页码（从1开始，调用方须已校验 >= 1）
     * @param size     每页大小（调用方须已校验 1..100）
     * @return 分页成员列表
     */
    public PageResult<FamilyMemberDTO> listMembersPaged(Long familyId, int page, int size) {
        long total = familyMemberRepository.countByFamilyId(familyId);
        if (total == 0) {
            return new PageResult<>(List.of(), 0L, page, size);
        }

        int offset = (page - 1) * size;
        List<FamilyMember> members = familyMemberRepository.findByFamilyIdPaged(familyId, offset, size);

        // 批量查询本页用户昵称，避免逐条查库
        List<Long> userIds = members.stream()
                .map(FamilyMember::getUserId)
                .collect(Collectors.toList());
        Map<Long, User> userMap = userIds.isEmpty()
                ? Map.of()
                : userRepository.findByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<FamilyMemberDTO> dtoList = members.stream().map(m -> {
            FamilyMemberDTO memberDTO = new FamilyMemberDTO();
            memberDTO.setUserId(m.getUserId());
            memberDTO.setRole(m.getRole());
            memberDTO.setJoinedTime(m.getJoinedTime());
            User user = userMap.get(m.getUserId());
            if (user != null) {
                memberDTO.setNickname(user.getNickname());
            }
            return memberDTO;
        }).collect(Collectors.toList());

        return new PageResult<>(dtoList, total, page, size);
    }

    /**
     * 移除家族成员
     *
     * @param familyId       家族ID
     * @param operatorUserId 操作者用户ID
     * @param targetUserId   被移除用户ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void removeMember(Long familyId, Long operatorUserId, Long targetUserId) {
        checkManager(familyId, operatorUserId);

        if (Objects.equals(operatorUserId, targetUserId)) {
            throw new BusinessException("不能移除自己");
        }

        FamilyMember targetMember = familyMemberRepository.findByFamilyIdAndUserId(familyId, targetUserId);
        if (targetMember == null) {
            throw new BusinessException("该用户不属于此家族");
        }

        // 管理员不能移除族长或其他管理员
        FamilyMember operatorMember = familyMemberRepository.findByFamilyIdAndUserId(familyId, operatorUserId);
        if (operatorMember != null
                && Objects.equals(operatorMember.getRole(), FamilyMemberRoleEnum.ADMIN.getCode())
                && !Objects.equals(targetMember.getRole(), FamilyMemberRoleEnum.MEMBER.getCode())) {
            throw new BusinessException("管理员只能移除普通成员");
        }

        familyMemberRepository.removeById(targetMember.getId());
        logger.info("Removed user={} from family={} by operator={}",
                targetUserId, familyId, operatorUserId);
        eventPublisher.publishEvent(MemberRemovedEvent.of(familyId, targetUserId));
    }

    /**
     * 刷新家族邀请码
     *
     * @param familyId       家族ID
     * @param operatorUserId 操作者用户ID
     * @param operatorName   操作者用户名
     * @param ipAddress      客户端IP
     * @return 新邀请码
     */
    @Transactional(rollbackFor = Exception.class)
    public String refreshInviteCode(Long familyId, Long operatorUserId, String operatorName, String ipAddress) {
        checkManager(familyId, operatorUserId);

        String newCode = generateUniqueInviteCode();
        Family family = familyRepository.findById(familyId);
        if (family == null) {
            throw new BusinessException("家族不存在");
        }
        family.setInviteCode(newCode);
        family.setUpdateTime(LocalDateTime.now());
        familyRepository.update(family);

        logger.info("Refreshed invite code for family={} by user={}", familyId, operatorUserId);
        eventPublisher.publishEvent(OperationPerformedEvent.of(operatorUserId, operatorName,
                "INVITE_CODE_REFRESH", "刷新家族邀请码", "family", familyId, familyId, ipAddress));
        return newCode;
    }

    /**
     * 设置成员角色
     *
     * @param familyId       家族ID
     * @param operatorUserId 操作者用户ID
     * @param targetUserId   目标用户ID
     * @param role           目标角色编码
     */
    @Transactional(rollbackFor = Exception.class)
    public void setMemberRole(Long familyId, Long operatorUserId, Long targetUserId, String role) {
        // 仅族长可设置角色
        checkOwner(familyId, operatorUserId);

        // 校验目标角色合法性
        FamilyMemberRoleEnum targetRole;
        try {
            targetRole = FamilyMemberRoleEnum.fromCode(role);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("无效的角色：" + role);
        }
        if (targetRole == FamilyMemberRoleEnum.OWNER) {
            throw new BusinessException("不能将成员设为族长");
        }

        // 不能修改族长角色
        FamilyMember targetMember = familyMemberRepository.findByFamilyIdAndUserId(familyId, targetUserId);
        if (targetMember == null) {
            throw new BusinessException("该用户不属于此家族");
        }
        if (Objects.equals(targetMember.getRole(), FamilyMemberRoleEnum.OWNER.getCode())) {
            throw new BusinessException("不能修改族长角色");
        }

        // 角色未变化则跳过
        if (Objects.equals(targetMember.getRole(), targetRole.getCode())) {
            return;
        }

        targetMember.setRole(targetRole.getCode());
        targetMember.setUpdateTime(LocalDateTime.now());
        familyMemberRepository.update(targetMember);

        logger.info("Set role={} for user={} in family={} by operator={}",
                targetRole.getCode(), targetUserId, familyId, operatorUserId);
        eventPublisher.publishEvent(
                MemberRoleChangedEvent.of(familyId, targetUserId, targetRole.getCode()));
    }

    /**
     * 切换用户当前家族
     *
     * @param userId   用户ID
     * @param familyId 目标家族ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void switchFamily(Long userId, Long familyId) {
        FamilyMember member = familyMemberRepository.findByFamilyIdAndUserId(familyId, userId);
        if (member == null) {
            throw new BusinessException("您不属于该家族");
        }

        markCurrentFamily(userId, familyId);

        logger.info("User {} switched to family {}", userId, familyId);
    }

    /**
     * 列出用户所属的所有家族
     *
     * @param userId 用户ID
     * @return 家族列表
     */
    public List<FamilyDTO> listMyFamilies(Long userId) {
        List<FamilyMember> memberships = familyMemberRepository.findByUserId(userId);
        if (memberships.isEmpty()) {
            return List.of();
        }

        // 批量查询所有家族，避免 N+1
        List<Long> familyIds = memberships.stream()
                .map(FamilyMember::getFamilyId)
                .collect(Collectors.toList());
        Map<Long, Family> familyMap = familyRepository.findByIds(familyIds).stream()
                .collect(Collectors.toMap(Family::getId, Function.identity()));

        List<FamilyDTO> result = new ArrayList<>();
        for (FamilyMember member : memberships) {
            Family family = familyMap.get(member.getFamilyId());
            if (family != null) {
                result.add(toDTO(family, member.getRole()));
            }
        }
        return result;
    }

    /**
     * 更新家族信息（堂号、祖籍）
     *
     * @param familyId 家族ID
     * @param dto      待更新的堂号与祖籍
     * @param operator 操作者上下文（用户ID、用户名、来源IP）
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateFamilyInfo(Long familyId, FamilyInfoUpdateDTO dto, OperatorContextDTO operator) {
        Long operatorUserId = operator.getUserId();
        checkManager(familyId, operatorUserId);

        Family family = familyRepository.findById(familyId);
        if (family == null) {
            throw new BusinessException("家族不存在");
        }
        family.updateHallInfo(dto.getHallName(), dto.getAncestralHome());
        family.setUpdateTime(LocalDateTime.now());
        familyRepository.update(family);

        logger.info("Updated family info for family={} by user={}", familyId, operatorUserId);
        eventPublisher.publishEvent(OperationPerformedEvent.of(operatorUserId, operator.getUsername(),
                "FAMILY_INFO_UPDATE", "更新家族信息(堂号/籍贯)", "family", familyId, familyId,
                operator.getIpAddress()));
    }

    /**
     * 更新辈分管理布局（行列数）
     *
     * @param familyId 家族ID
     * @param dto      目标行列布局
     * @param operator 操作者上下文（用户ID、用户名、来源IP）
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateGenerationLayout(Long familyId, GenerationLayoutDTO dto, OperatorContextDTO operator) {
        Long operatorUserId = operator.getUserId();
        Integer cols = dto.getCols();
        Integer rows = dto.getRows();
        checkManager(familyId, operatorUserId);

        Family family = familyRepository.findById(familyId);
        if (family == null) {
            throw new BusinessException("家族不存在");
        }
        family.setGenerationCols(cols);
        family.setGenerationRows(rows);
        family.setUpdateTime(LocalDateTime.now());
        familyRepository.update(family);

        logger.info("Updated generation layout for family={} cols={} rows={} by user={}",
                familyId, cols, rows, operatorUserId);
        eventPublisher.publishEvent(OperationPerformedEvent.of(operatorUserId, operator.getUsername(),
                "GENERATION_LAYOUT", "保存辈分管理行列布局", "generation", null, familyId,
                operator.getIpAddress()));
    }

    /**
     * 校验操作者是否为族长
     */
    private void checkOwner(Long familyId, Long operatorUserId) {
        FamilyMember member = familyMemberRepository.findByFamilyIdAndUserId(familyId, operatorUserId);
        if (member == null || !Objects.equals(member.getRole(), FamilyMemberRoleEnum.OWNER.getCode())) {
            throw new BusinessException("仅族长可执行此操作");
        }
    }

    /**
     * 校验操作者是否为族长或管理员
     */
    private void checkManager(Long familyId, Long operatorUserId) {
        FamilyMember member = familyMemberRepository.findByFamilyIdAndUserId(familyId, operatorUserId);
        if (member == null) {
            throw new BusinessException("您不属于此家族");
        }
        String role = member.getRole();
        if (!Objects.equals(role, FamilyMemberRoleEnum.OWNER.getCode())
                && !Objects.equals(role, FamilyMemberRoleEnum.ADMIN.getCode())) {
            throw new BusinessException("仅管理员可执行此操作");
        }
    }

    /**
     * 生成随机邀请码（不检查唯一性）
     */
    private String generateInviteCode() {
        StringBuilder sb = new StringBuilder(FamilyTreeConsts.INVITE_CODE_LENGTH);
        for (int i = 0; i < FamilyTreeConsts.INVITE_CODE_LENGTH; i++) {
            sb.append(INVITE_CODE_CHARS.charAt(
                    secureRandom.nextInt(INVITE_CODE_CHARS.length())));
        }
        return sb.toString();
    }

    /**
     * 生成全局唯一的邀请码，碰撞时自动重试
     *
     * @return 未使用的邀请码
     * @throws BusinessException 超过最大重试次数时抛出
     */
    private String generateUniqueInviteCode() {
        for (int i = 0; i < INVITE_CODE_MAX_RETRIES; i++) {
            String code = generateInviteCode();
            if (familyRepository.findByInviteCode(code) == null) {
                return code;
            }
            logger.warn("Invite code collision detected, retrying ({}/{})",
                    i + 1, INVITE_CODE_MAX_RETRIES);
        }
        throw new BusinessException("邀请码生成失败，请稍后重试");
    }

    /**
     * 将用户此前的散落数据迁移到指定家族（仅首个家族调用）。
     * 更新各 domain 表中 user_id 对应记录的 family_id 字段。
     *
     * <p>多家族场景不能调用它：那些 update 形如 SET family_id = 新家族 WHERE user_id = 我，
     * 会把已有家族的节点、关系、世代、祭祀整体搬空。</p>
     */
    private void migrateUserDataToFamily(Long userId, Long familyId) {
        familyNodeRepository.updateFamilyIdByUserId(userId, familyId);
        familyRelationRepository.updateFamilyIdByUserId(userId, familyId);
        familyGenerationRepository.updateFamilyIdByUserId(userId, familyId);
        familyOfferingRepository.updateFamilyIdByUserId(userId, familyId);
    }

    /**
     * 把指定家族标记为该账号的当前家族
     *
     * @param userId   用户ID
     * @param familyId 目标家族ID
     */
    private void markCurrentFamily(Long userId, Long familyId) {
        User user = userRepository.findById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        user.setCurrentFamilyId(familyId);
        user.setUpdateTime(LocalDateTime.now());
        userRepository.update(user);
    }

    /**
     * 从成员记录中选出当前家族对应的行：优先 account.current_family_id 指向且仍在册的家族，
     * 该列为空或指向已不属于的家族时回退第一条。
     *
     * @param userId        用户ID
     * @param memberRecords 该账号的在册成员记录，调用方保证非空
     * @return 当前家族对应的成员记录
     */
    private FamilyMember pickCurrentMember(Long userId, List<FamilyMember> memberRecords) {
        User user = userRepository.findById(userId);
        Long currentFamilyId = user == null ? null : user.getCurrentFamilyId();
        if (currentFamilyId == null) {
            return memberRecords.get(0);
        }
        return memberRecords.stream()
                .filter(item -> Objects.equals(item.getFamilyId(), currentFamilyId))
                .findFirst()
                .orElse(memberRecords.get(0));
    }

    private FamilyDTO toDTO(Family family, String currentRole) {
        FamilyDTO dto = new FamilyDTO();
        dto.setId(family.getId());
        dto.setName(family.getName());
        dto.setInviteCode(family.getInviteCode());
        dto.setCreatorId(family.getCreatorId());
        dto.setCurrentRole(currentRole);
        dto.setCreateTime(family.getCreateTime());
        dto.setHallName(family.getHallName());
        dto.setAncestralHome(family.getAncestralHome());
        dto.setGenerationCols(family.getGenerationCols() != null ? family.getGenerationCols() : 5);
        dto.setGenerationRows(family.getGenerationRows() != null ? family.getGenerationRows() : 5);
        return dto;
    }
}
