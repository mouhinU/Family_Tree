package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.constant.AccountConsts;
import com.mouhin.family.tree.common.enums.FamilyMemberRoleEnum;
import com.mouhin.family.tree.common.enums.NodeLinkSourceEnum;
import com.mouhin.family.tree.common.enums.NodeLinkTypeEnum;
import com.mouhin.family.tree.common.exception.AccessDeniedException;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.common.exception.ConflictException;
import com.mouhin.family.tree.domain.entity.CrossFamilyLink;
import com.mouhin.family.tree.domain.entity.FamilyMember;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyUserNode;
import com.mouhin.family.tree.domain.entity.User;
import com.mouhin.family.tree.domain.event.OperationPerformedEvent;
import com.mouhin.family.tree.domain.event.UserNodeBoundEvent;
import com.mouhin.family.tree.domain.event.UserNodeUnboundEvent;
import com.mouhin.family.tree.domain.repository.CrossFamilyLinkRepository;
import com.mouhin.family.tree.domain.repository.FamilyMemberRepository;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyUserNodeRepository;
import com.mouhin.family.tree.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 用户-家族-族谱节点绑定应用服务单元测试。
 * 覆盖：标记/取消标记、跨家族节点校验、改名同步昵称、被绑定节点删除拦截、绑定后账号资料回填、
 * ACCOUNT 通道跨族自动成链同步。
 *
 * @author Family-Tree
 * @date 2026-11-05
 */
@ExtendWith(MockitoExtension.class)
class FamilyUserNodeApplicationServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long FAMILY_ID = 100L;
    private static final Long NODE_ID = 7L;

    @Mock
    private FamilyUserNodeRepository familyUserNodeRepository;

    @Mock
    private FamilyNodeRepository familyNodeRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private FamilyMemberRepository familyMemberRepository;

    @Mock
    private UserAuthApplicationService userAuthApplicationService;

    @Mock
    private CrossFamilyLinkRepository crossFamilyLinkRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private FamilyUserNodeApplicationService familyUserNodeApplicationService;

    @BeforeEach
    void setUp() {
        lenient().when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID))
                .thenReturn(member(1L, USER_ID));
    }

    // ========== 标记为我 ==========

    @Test
    void bindMyNode_noExistingBinding_savesNewBinding() {
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node(NODE_ID, FAMILY_ID));

        familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID);

        ArgumentCaptor<FamilyUserNode> captor = ArgumentCaptor.forClass(FamilyUserNode.class);
        verify(familyUserNodeRepository).save(captor.capture());
        assertEquals(FAMILY_ID, captor.getValue().getFamilyId());
        assertEquals(USER_ID, captor.getValue().getUserId());
        assertEquals(NODE_ID, captor.getValue().getNodeId());
    }

    @Test
    void bindMyNode_existingBinding_repointsToNewNode() {
        FamilyUserNode existing = binding(5L, NODE_ID);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(existing);
        when(familyNodeRepository.findById(8L)).thenReturn(node(8L, FAMILY_ID));

        familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, 8L);

        ArgumentCaptor<FamilyUserNode> captor = ArgumentCaptor.forClass(FamilyUserNode.class);
        verify(familyUserNodeRepository).update(captor.capture());
        assertEquals(Long.valueOf(8L), captor.getValue().getNodeId());
        verify(familyUserNodeRepository, never()).save(any());
    }

    @Test
    void bindMyNode_sameNodeTwice_writesNothing() {
        FamilyUserNode existing = binding(5L, NODE_ID);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(existing);
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(existing);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node(NODE_ID, FAMILY_ID));

        familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID);

        verify(familyUserNodeRepository, never()).save(any());
        verify(familyUserNodeRepository, never()).update(any());
    }

    @Test
    void bindMyNode_nullNodeId_removesBinding() {
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID))
                .thenReturn(binding(5L, NODE_ID));

        familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, null);

        verify(familyUserNodeRepository).removeByFamilyIdAndUserId(FAMILY_ID, USER_ID);
    }

    @Test
    void bindMyNode_notBoundAndUnbindRequest_writesNothing() {
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);

        familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, null);

        verify(familyUserNodeRepository, never()).removeByFamilyIdAndUserId(FAMILY_ID, USER_ID);
    }

    @Test
    void bindMyNode_withoutFamily_throws() {
        assertThrows(BusinessException.class,
                () -> familyUserNodeApplicationService.bindMyNode(null, USER_ID, NODE_ID));
    }

    @Test
    void bindMyNode_removedMember_rejectedBeforeBindingAccess() {
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID));

        assertEquals(403, exception.getHttpStatus());
        verifyNoInteractions(familyUserNodeRepository, familyNodeRepository, userRepository, eventPublisher);
    }

    @Test
    void bindMyNode_nodeBelongsToOtherFamily_throws() {
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node(NODE_ID, 999L));

        assertThrows(BusinessException.class,
                () -> familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID));

        verify(familyUserNodeRepository, never()).save(any());
    }

    @Test
    void bindMyNode_nodeNotFound_throws() {
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(null);

        assertThrows(BusinessException.class,
                () -> familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID));
    }

    @Test
    void bindMyNode_nodeMarkedByAnotherRealUser_rejectsWithoutChangingBindings() {
        Long targetNodeId = 8L;
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID))
                .thenReturn(binding(5L, NODE_ID));
        when(familyNodeRepository.findById(targetNodeId)).thenReturn(node(targetNodeId, FAMILY_ID));
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, targetNodeId))
                .thenReturn(userBinding(2L, targetNodeId));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, targetNodeId));

        assertEquals(409, exception.getHttpStatus());
        verify(familyUserNodeRepository, never()).save(any());
        verify(familyUserNodeRepository, never()).update(any());
        verify(familyUserNodeRepository, never()).removeByFamilyIdAndUserId(any(), any());
        verifyNoInteractions(userRepository, eventPublisher);
    }

    @Test
    void bindMyNode_nodeMarkedByAutoAccount_rejectsWithoutReclaimingAccount() {
        Long autoUserId = 90L;
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node(NODE_ID, FAMILY_ID));
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID))
                .thenReturn(userBinding(autoUserId, NODE_ID));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID));

        assertEquals(409, exception.getHttpStatus());
        verify(familyUserNodeRepository, never()).save(any());
        verify(familyUserNodeRepository, never()).update(any());
        verify(familyUserNodeRepository, never()).removeByFamilyIdAndUserId(any(), any());
        verifyNoInteractions(userRepository, eventPublisher);
    }

    @Test
    void bindMyNode_concurrentBindingOnSave_returnsConflictWithoutSideEffects() {
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node(NODE_ID, FAMILY_ID));
        when(familyUserNodeRepository.save(any())).thenThrow(new DuplicateKeyException("duplicate node binding"));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID));

        assertEquals(409, exception.getHttpStatus());
        verifyNoInteractions(userRepository, eventPublisher);
    }

    @Test
    void bindMyNode_concurrentBindingOnUpdate_returnsConflictWithoutSideEffects() {
        Long targetNodeId = 8L;
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID))
                .thenReturn(binding(5L, NODE_ID));
        when(familyNodeRepository.findById(targetNodeId)).thenReturn(node(targetNodeId, FAMILY_ID));
        doThrow(new DuplicateKeyException("duplicate node binding"))
                .when(familyUserNodeRepository).update(any());

        ConflictException exception = assertThrows(ConflictException.class,
                () -> familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, targetNodeId));

        assertEquals(409, exception.getHttpStatus());
        verifyNoInteractions(userRepository, eventPublisher);
    }

    // ========== 绑定查询 ==========

    @Test
    void getBoundNodeId_returnsNodeIdWhenBound() {
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID))
                .thenReturn(binding(5L, NODE_ID));

        assertEquals(NODE_ID, familyUserNodeApplicationService.getBoundNodeId(FAMILY_ID, USER_ID));
    }

    @Test
    void getBoundNodeId_returnsNullWhenUnbound() {
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);

        assertNull(familyUserNodeApplicationService.getBoundNodeId(FAMILY_ID, USER_ID));
    }

    @Test
    void getBoundNodeId_missingFamilyId_returnsNullWithoutQuery() {
        assertNull(familyUserNodeApplicationService.getBoundNodeId(null, USER_ID));

        verify(familyUserNodeRepository, never()).findByFamilyIdAndUserId(any(), any());
    }

    @Test
    void listBindingsByFamily_buildsUserIdToNodeIdMap() {
        when(familyUserNodeRepository.findByFamilyId(FAMILY_ID))
                .thenReturn(List.of(userBinding(USER_ID, NODE_ID), userBinding(2L, 8L)));

        Map<Long, Long> bindings = familyUserNodeApplicationService.listBindingsByFamily(FAMILY_ID);

        assertEquals(2, bindings.size());
        assertEquals(NODE_ID, bindings.get(USER_ID));
        assertEquals(Long.valueOf(8L), bindings.get(2L));
    }

    // ========== 改名同步昵称 ==========

    @Test
    void syncNicknameFromNode_updatesBoundUserNickname() {
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID))
                .thenReturn(binding(5L, NODE_ID));
        User user = new User();
        user.setId(USER_ID);
        user.setNickname("旧名");
        when(userRepository.findById(USER_ID)).thenReturn(user);

        familyUserNodeApplicationService.syncNicknameFromNode(FAMILY_ID, NODE_ID, "新名");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).update(captor.capture());
        assertEquals("新名", captor.getValue().getNickname());
    }

    @Test
    void syncNicknameFromNode_noBinding_touchesNoUser() {
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);

        familyUserNodeApplicationService.syncNicknameFromNode(FAMILY_ID, NODE_ID, "新名");

        verify(userRepository, never()).findById(any());
        verify(userRepository, never()).update(any());
    }

    @Test
    void syncNicknameFromNode_nameUnchanged_skipsUpdate() {
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID))
                .thenReturn(binding(5L, NODE_ID));
        User user = new User();
        user.setId(USER_ID);
        user.setNickname("同名");
        when(userRepository.findById(USER_ID)).thenReturn(user);

        familyUserNodeApplicationService.syncNicknameFromNode(FAMILY_ID, NODE_ID, "同名");

        verify(userRepository, never()).update(any());
    }

    @Test
    void syncNicknameFromNode_blankName_skipsUpdate() {
        familyUserNodeApplicationService.syncNicknameFromNode(FAMILY_ID, NODE_ID, "  ");

        verify(familyUserNodeRepository, never()).findByFamilyIdAndNodeId(any(), any());
    }

    // ========== 删除处置（区分自动绑定与真人标记） ==========

    @Test
    void prepareForNodeDeletion_freeNode_passes() {
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);

        familyUserNodeApplicationService.prepareForNodeDeletion(FAMILY_ID, NODE_ID);

        verify(userRepository, never()).deleteById(any());
    }

    @Test
    void prepareForNodeDeletion_realUserBinding_throwsAndKeepsAccount() {
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID))
                .thenReturn(userBinding(USER_ID, NODE_ID));
        when(userRepository.findById(USER_ID)).thenReturn(user(USER_ID, "zhangsan"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> familyUserNodeApplicationService.prepareForNodeDeletion(FAMILY_ID, NODE_ID));
        assertTrue(ex.getMessage().contains("解除标记"));
        verify(userRepository, never()).deleteById(any());
        verify(familyUserNodeRepository, never()).removeByFamilyIdAndUserId(any(), any());
    }

    @Test
    void prepareForNodeDeletion_autoAccountBinding_reclaimsAndPasses() {
        Long autoUserId = 90L;
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID))
                .thenReturn(userBinding(autoUserId, NODE_ID));
        when(userRepository.findById(autoUserId)).thenReturn(autoUser(autoUserId, "张大爷"));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId))
                .thenReturn(member(8L, autoUserId));

        familyUserNodeApplicationService.prepareForNodeDeletion(FAMILY_ID, NODE_ID);

        verify(familyUserNodeRepository).removeByFamilyIdAndUserId(FAMILY_ID, autoUserId);
        verify(userRepository).deleteById(autoUserId);
        verify(familyMemberRepository).removeById(8L);
    }

    // ========== 开通账号即绑定 ==========

    @Test
    void provisionAndBindNodeAccount_cleanFreeName_usesNameAsUsername() {
        Long autoUserId = 90L;
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("张大爷");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);
        when(userRepository.findByUsername("张大爷")).thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD)).thenReturn(autoUserId);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);

        Long result = familyUserNodeApplicationService.provisionAndBindNodeAccount(node);

        assertEquals(autoUserId, result);
        verify(userAuthApplicationService).provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD);
        ArgumentCaptor<FamilyUserNode> captor = ArgumentCaptor.forClass(FamilyUserNode.class);
        verify(familyUserNodeRepository).save(captor.capture());
        assertEquals(FAMILY_ID, captor.getValue().getFamilyId());
        assertEquals(autoUserId, captor.getValue().getUserId());
        assertEquals(NODE_ID, captor.getValue().getNodeId());
    }

    @Test
    void provisionAndBindNodeAccount_nameTaken_fallsBackToFpUsername() {
        Long autoUserId = 90L;
        String fallbackUsername = AccountConsts.NODE_ACCOUNT_USERNAME_PREFIX + NODE_ID;
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("蒙永成");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);
        when(userRepository.findByUsername("蒙永成")).thenReturn(user(10L, "蒙永成"));
        when(userRepository.findByUsername(fallbackUsername)).thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                fallbackUsername, "蒙永成", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD)).thenReturn(autoUserId);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);

        Long result = familyUserNodeApplicationService.provisionAndBindNodeAccount(node);

        assertEquals(autoUserId, result);
        verify(userAuthApplicationService).provisionAccount(
                fallbackUsername, "蒙永成", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD);
        verify(familyUserNodeRepository).save(any());
    }

    @Test
    void provisionAndBindNodeAccount_concurrentUsernameCollision_retriesWithDeterministicFpUsername() {
        Long autoUserId = 90L;
        String fallbackUsername = AccountConsts.NODE_ACCOUNT_USERNAME_PREFIX + NODE_ID;
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("张大爷");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);
        when(userRepository.findByUsername("张大爷")).thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD))
                .thenThrow(new DuplicateKeyException("duplicate username"))
                .thenReturn(autoUserId);
        when(userAuthApplicationService.provisionAccount(
                fallbackUsername, "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD)).thenReturn(autoUserId);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);

        Long result = familyUserNodeApplicationService.provisionAndBindNodeAccount(node);

        assertEquals(autoUserId, result);
        verify(userAuthApplicationService).provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD);
        verify(userAuthApplicationService).provisionAccount(
                fallbackUsername, "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD);
        verify(familyMemberRepository).save(any());
        verify(familyUserNodeRepository).save(any());
    }

    @Test
    void provisionAndBindNodeAccount_maskedName_fallsBackToFpUsername() {
        Long autoUserId = 90L;
        String fallbackUsername = AccountConsts.NODE_ACCOUNT_USERNAME_PREFIX + NODE_ID;
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("蒙**");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);
        when(userRepository.findByUsername(fallbackUsername)).thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                fallbackUsername, "蒙**", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD)).thenReturn(autoUserId);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);

        Long result = familyUserNodeApplicationService.provisionAndBindNodeAccount(node);

        assertEquals(autoUserId, result);
        // 脱敏姓名不应被拿去查占用，直接兜底 fp_编号
        verify(userRepository, never()).findByUsername("蒙**");
        verify(userAuthApplicationService).provisionAccount(
                fallbackUsername, "蒙**", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD);
    }

    @Test
    void provisionAndBindNodeAccount_fallbackTakenByRealUser_createsDistinctAccount() {
        Long autoUserId = 90L;
        String fallbackUsername = AccountConsts.NODE_ACCOUNT_USERNAME_PREFIX + NODE_ID;
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("蒙永成");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);
        when(userRepository.findByUsername("蒙永成")).thenReturn(user(10L, "蒙永成"));
        when(userRepository.findByUsername(fallbackUsername)).thenReturn(user(11L, fallbackUsername));
        when(userRepository.findByUsername(argThat(name -> name != null && name.startsWith(fallbackUsername + "_"))))
                .thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                argThat(name -> name != null && name.startsWith(fallbackUsername + "_")),
                eq("蒙永成"), eq(AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD))).thenReturn(autoUserId);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);

        assertEquals(autoUserId, familyUserNodeApplicationService.provisionAndBindNodeAccount(node));

        verify(userAuthApplicationService, never()).provisionAccount(
                fallbackUsername, "蒙永成", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD);
        verify(userAuthApplicationService, never()).provisionAccount(
                "蒙永成", "蒙永成", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD);
        verify(familyMemberRepository).findByFamilyIdAndUserId(FAMILY_ID, autoUserId);
        verify(familyUserNodeRepository).save(any());
    }

    @Test
    void provisionAndBindNodeAccount_nodeBoundConcurrently_rejectsWithoutAddingMembership() {
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("张大爷");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID))
                .thenReturn(null, userBinding(USER_ID, NODE_ID));
        when(userRepository.findByUsername("张大爷")).thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD)).thenReturn(90L);

        assertThrows(BusinessException.class,
                () -> familyUserNodeApplicationService.provisionAndBindNodeAccount(node));

        verifyNoInteractions(familyMemberRepository);
        verify(familyUserNodeRepository, never()).save(any());
        verify(userRepository, never()).update(any());
    }

    @Test
    void provisionAndBindNodeAccount_accountBoundToOtherNode_rejectsWithoutRepointing() {
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("张大爷");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);
        when(userRepository.findByUsername("张大爷")).thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD)).thenReturn(90L);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, 90L))
                .thenReturn(binding(91L, 8L));

        assertThrows(BusinessException.class,
                () -> familyUserNodeApplicationService.provisionAndBindNodeAccount(node));

        verifyNoInteractions(familyMemberRepository);
        verify(familyUserNodeRepository, never()).update(any());
        verify(familyUserNodeRepository, never()).save(any());
    }

    @Test
    void provisionAndBindNodeAccount_databaseUniqueConflict_returnsBusinessFailure() {
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("张大爷");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);
        when(userRepository.findByUsername("张大爷")).thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD)).thenReturn(90L);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, 90L)).thenReturn(null);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, 90L)).thenReturn(null);
        when(familyUserNodeRepository.save(any())).thenThrow(new DuplicateKeyException("duplicate binding"));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> familyUserNodeApplicationService.provisionAndBindNodeAccount(node));

        assertEquals(409, exception.getHttpStatus());
        assertTrue(exception.getMessage().contains("已被绑定"));
        verify(userAuthApplicationService).provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD);
        verify(userAuthApplicationService, never()).provisionAccount(
                AccountConsts.NODE_ACCOUNT_USERNAME_PREFIX + NODE_ID,
                "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD);
        verify(userRepository, never()).update(any());
    }

    @Test
    void provisionAndBindNodeAccount_alreadyBoundAutoAccount_reusesWithoutProvisioning() {
        Long autoUserId = 90L;
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("张大爷");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID))
                .thenReturn(userBinding(autoUserId, NODE_ID));
        when(userRepository.findById(autoUserId)).thenReturn(autoUser(autoUserId, "张大爷"));

        Long result = familyUserNodeApplicationService.provisionAndBindNodeAccount(node);

        assertEquals(autoUserId, result);
        verify(userAuthApplicationService, never()).provisionAccount(any(), any(), any());
        verify(familyUserNodeRepository, never()).save(any());
    }

    @Test
    void provisionAndBindNodeAccount_nodeClaimedByRealUser_skipsProvisioning() {
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("张大爷");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID))
                .thenReturn(userBinding(USER_ID, NODE_ID));
        when(userRepository.findById(USER_ID)).thenReturn(user(USER_ID, "zhangsan"));

        Long result = familyUserNodeApplicationService.provisionAndBindNodeAccount(node);

        assertEquals(USER_ID, result);
        verify(userAuthApplicationService, never()).provisionAccount(any(), any(), any());
        verify(familyUserNodeRepository, never()).save(any());
    }

    @Test
    void provisionAndBindNodeAccount_absentMember_createsMemberRole() {
        Long autoUserId = 90L;
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("张大爷");
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);
        when(userRepository.findByUsername("张大爷")).thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD)).thenReturn(autoUserId);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);

        familyUserNodeApplicationService.provisionAndBindNodeAccount(node);

        ArgumentCaptor<FamilyMember> captor = ArgumentCaptor.forClass(FamilyMember.class);
        verify(familyMemberRepository).save(captor.capture());
        assertEquals(FAMILY_ID, captor.getValue().getFamilyId());
        assertEquals(autoUserId, captor.getValue().getUserId());
        assertEquals(FamilyMemberRoleEnum.MEMBER.getCode(), captor.getValue().getRole());
    }

    @Test
    void provisionAndBindNodeAccount_existingMemberRoleNotOverwritten() {
        Long autoUserId = 90L;
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("张大爷");
        FamilyMember existing = new FamilyMember();
        existing.setFamilyId(FAMILY_ID);
        existing.setUserId(autoUserId);
        existing.setRole(FamilyMemberRoleEnum.ADMIN.getCode());
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);
        when(userRepository.findByUsername("张大爷")).thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD)).thenReturn(autoUserId);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(existing);

        familyUserNodeApplicationService.provisionAndBindNodeAccount(node);

        verify(familyMemberRepository, never()).save(any());
    }

    // ========== 节点占用保护 ==========

    @Test
    void bindMyNode_removedMember_cannotReclaimAutoAccount() {
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);

        assertThrows(AccessDeniedException.class,
                () -> familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID));

        verifyNoInteractions(familyUserNodeRepository, familyNodeRepository, userRepository, eventPublisher);
    }

    // ========== 绑定后账号资料回填 ==========

    @Test
    void bindMyNode_emptyProfile_backfillsFromNode() {
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setGender(2);
        node.setBirthDate(LocalDate.of(1991, 11, 5));
        node.setLunarBirthDate("一九九一年十月初十");
        node.setBirthCalendar(2);
        node.setGeneration(14);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node);
        when(userRepository.findById(USER_ID)).thenReturn(user(USER_ID, "胡兰"));

        familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).update(captor.capture());
        assertEquals(Integer.valueOf(2), captor.getValue().getGender());
        assertEquals("1991-11-05", captor.getValue().getBirthDate());
        assertEquals("一九九一年十月初十", captor.getValue().getLunarBirthDate());
        assertEquals(Integer.valueOf(2), captor.getValue().getBirthCalendar());
        // V39 起世代不回填：辈分只存节点层，账号无 generation 字段
    }

    @Test
    void bindMyNode_profileAlreadyFilled_keepsUserValues() {
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setBirthDate(LocalDate.of(1991, 11, 5));
        node.setGeneration(14);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node);
        User filled = user(USER_ID, "胡兰");
        filled.setBirthDate("1991-09-29");
        filled.setBirthCalendar(1);
        when(userRepository.findById(USER_ID)).thenReturn(filled);

        familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID);

        verify(userRepository, never()).update(any());
    }

    @Test
    void provisionAndBindNodeAccount_newAutoAccount_backfillsProfileFromNode() {
        Long autoUserId = 90L;
        FamilyNode node = node(NODE_ID, FAMILY_ID);
        node.setName("张大爷");
        node.setGender(1);
        node.setBirthDate(LocalDate.of(1960, 3, 1));
        node.setGeneration(12);
        when(familyUserNodeRepository.findByFamilyIdAndNodeId(FAMILY_ID, NODE_ID)).thenReturn(null);
        when(userRepository.findByUsername("张大爷")).thenReturn(null);
        when(userAuthApplicationService.provisionAccount(
                "张大爷", "张大爷", AccountConsts.NODE_ACCOUNT_INITIAL_PASSWORD)).thenReturn(autoUserId);
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, autoUserId)).thenReturn(null);
        when(userRepository.findById(autoUserId)).thenReturn(autoUser(autoUserId, "张大爷"));

        familyUserNodeApplicationService.provisionAndBindNodeAccount(node);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).update(captor.capture());
        assertEquals(Integer.valueOf(1), captor.getValue().getGender());
        assertEquals("1960-03-01", captor.getValue().getBirthDate());
    }

    // ========== ACCOUNT 通道自动成链（跨族绑定同步，事件监听器事务提交后调用） ==========

    @Test
    void bindMyNode_bind_publishesUserNodeBoundEvent() {
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID)).thenReturn(null);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node(NODE_ID, FAMILY_ID));

        familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, NODE_ID);

        ArgumentCaptor<UserNodeBoundEvent> captor = ArgumentCaptor.forClass(UserNodeBoundEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertEquals(FAMILY_ID, captor.getValue().familyId());
        assertEquals(USER_ID, captor.getValue().userId());
        assertEquals(NODE_ID, captor.getValue().nodeId());
        // 链接同步不随绑定事务内联执行，交由监听器在提交后处理
        verifyNoInteractions(crossFamilyLinkRepository);
    }

    @Test
    void bindMyNode_unbind_publishesUserNodeUnboundEvent() {
        when(familyUserNodeRepository.findByFamilyIdAndUserId(FAMILY_ID, USER_ID))
                .thenReturn(binding(5L, NODE_ID));

        familyUserNodeApplicationService.bindMyNode(FAMILY_ID, USER_ID, null);

        ArgumentCaptor<UserNodeUnboundEvent> captor = ArgumentCaptor.forClass(UserNodeUnboundEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertEquals(FAMILY_ID, captor.getValue().familyId());
        assertEquals(USER_ID, captor.getValue().userId());
        assertEquals(NODE_ID, captor.getValue().nodeId());
        verifyNoInteractions(crossFamilyLinkRepository);
    }

    @Test
    void syncAccountLinksForUser_secondFamilyBinding_createsAccountBloodLink() {
        when(userRepository.findById(USER_ID)).thenReturn(user(USER_ID, "mengziyu"));
        when(familyUserNodeRepository.findByUserId(USER_ID))
                .thenReturn(List.of(binding(5L, NODE_ID), otherFamilyBinding(200L, 21L)));

        familyUserNodeApplicationService.syncAccountLinksForUser(USER_ID, NODE_ID);

        ArgumentCaptor<CrossFamilyLink> captor = ArgumentCaptor.forClass(CrossFamilyLink.class);
        verify(crossFamilyLinkRepository).save(captor.capture());
        CrossFamilyLink link = captor.getValue();
        // 端点规范化：小节点ID落 src 列，家族列随之对调
        assertEquals(NODE_ID, link.getSrcNodeId());
        assertEquals(FAMILY_ID, link.getSrcFamilyId());
        assertEquals(Long.valueOf(21L), link.getDstNodeId());
        assertEquals(Long.valueOf(200L), link.getDstFamilyId());
        assertEquals(NodeLinkTypeEnum.BLOOD.getCode(), link.getLinkType());
        assertEquals(NodeLinkSourceEnum.ACCOUNT.getCode(), link.getSource());
        assertNull(link.getConfirmedBy());
        verify(eventPublisher).publishEvent(any(OperationPerformedEvent.class));
    }

    @Test
    void syncAccountLinksForUser_sameFamilyBindings_createsNoLink() {
        when(userRepository.findById(USER_ID)).thenReturn(user(USER_ID, "mengziyu"));
        when(familyUserNodeRepository.findByUserId(USER_ID))
                .thenReturn(List.of(binding(5L, NODE_ID), binding(6L, 8L)));

        familyUserNodeApplicationService.syncAccountLinksForUser(USER_ID, NODE_ID);

        verify(crossFamilyLinkRepository, never()).save(any());
        verify(crossFamilyLinkRepository, never()).update(any());
    }

    @Test
    void syncAccountLinksForUser_suggestedLinkBetweenBoundPair_upgradedToAccountSilently() {
        CrossFamilyLink suggested = link(9L, FAMILY_ID, NODE_ID, 200L, 21L, NodeLinkSourceEnum.SUGGESTED);
        suggested.setConfirmedBy(88L);
        when(userRepository.findById(USER_ID)).thenReturn(user(USER_ID, "mengziyu"));
        when(familyUserNodeRepository.findByUserId(USER_ID))
                .thenReturn(List.of(binding(5L, NODE_ID), otherFamilyBinding(200L, 21L)));
        when(crossFamilyLinkRepository.findByNodePair(NODE_ID, 21L)).thenReturn(suggested);

        familyUserNodeApplicationService.syncAccountLinksForUser(USER_ID, NODE_ID);

        ArgumentCaptor<CrossFamilyLink> captor = ArgumentCaptor.forClass(CrossFamilyLink.class);
        verify(crossFamilyLinkRepository).update(captor.capture());
        assertEquals(Long.valueOf(9L), captor.getValue().getId());
        assertEquals(NodeLinkSourceEnum.ACCOUNT.getCode(), captor.getValue().getSource());
        assertNull(captor.getValue().getConfirmedBy());
        verify(crossFamilyLinkRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any(OperationPerformedEvent.class));
    }

    @Test
    void syncAccountLinksForUser_manualLinkBetweenBoundPair_leftUntouched() {
        when(userRepository.findById(USER_ID)).thenReturn(user(USER_ID, "mengziyu"));
        when(familyUserNodeRepository.findByUserId(USER_ID))
                .thenReturn(List.of(binding(5L, NODE_ID), otherFamilyBinding(200L, 21L)));
        when(crossFamilyLinkRepository.findByNodePair(NODE_ID, 21L))
                .thenReturn(link(9L, FAMILY_ID, NODE_ID, 200L, 21L, NodeLinkSourceEnum.MANUAL));

        familyUserNodeApplicationService.syncAccountLinksForUser(USER_ID, NODE_ID);

        verify(crossFamilyLinkRepository, never()).save(any());
        verify(crossFamilyLinkRepository, never()).update(any());
        verify(crossFamilyLinkRepository, never()).removeById(any());
        verify(eventPublisher, never()).publishEvent(any(OperationPerformedEvent.class));
    }

    @Test
    void syncAccountLinksForUser_bindingsReleased_removesStaleAccountLinkAndKeepsManual() {
        when(userRepository.findById(USER_ID)).thenReturn(user(USER_ID, "mengziyu"));
        when(familyUserNodeRepository.findByUserId(USER_ID)).thenReturn(List.of());
        when(crossFamilyLinkRepository.findByNodeId(NODE_ID)).thenReturn(List.of(
                link(9L, FAMILY_ID, NODE_ID, 200L, 21L, NodeLinkSourceEnum.ACCOUNT),
                link(10L, FAMILY_ID, NODE_ID, 200L, 21L, NodeLinkSourceEnum.MANUAL)));

        familyUserNodeApplicationService.syncAccountLinksForUser(USER_ID, NODE_ID);

        verify(crossFamilyLinkRepository).removeById(9L);
        verify(crossFamilyLinkRepository, never()).removeById(10L);
        verify(eventPublisher).publishEvent(any(OperationPerformedEvent.class));
    }

    @Test
    void syncAccountLinksForUser_autoAccountUser_linksLikeRealUser() {
        when(userRepository.findById(USER_ID)).thenReturn(autoUser(USER_ID, "fp_7"));
        when(familyUserNodeRepository.findByUserId(USER_ID))
                .thenReturn(List.of(binding(5L, NODE_ID), otherFamilyBinding(200L, 21L)));

        familyUserNodeApplicationService.syncAccountLinksForUser(USER_ID, NODE_ID);

        // 2026-11-21 口径修订：自动账号两族绑定同样成链（绑定即本人操作证明）
        ArgumentCaptor<CrossFamilyLink> captor = ArgumentCaptor.forClass(CrossFamilyLink.class);
        verify(crossFamilyLinkRepository).save(captor.capture());
        assertEquals(NodeLinkSourceEnum.ACCOUNT.getCode(), captor.getValue().getSource());
    }

    @Test
    void syncAccountLinksForUser_userNotFound_doesNothing() {
        when(userRepository.findById(USER_ID)).thenReturn(null);

        familyUserNodeApplicationService.syncAccountLinksForUser(USER_ID, NODE_ID);

        verifyNoInteractions(crossFamilyLinkRepository);
        verifyNoInteractions(familyUserNodeRepository);
    }

    // ========== 辅助方法 ==========

    private FamilyNode node(Long id, Long familyId) {
        FamilyNode node = new FamilyNode();
        node.setId(id);
        node.setFamilyId(familyId);
        return node;
    }

    private User user(Long id, String username) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setAutoAccount(false);
        return user;
    }

    private User autoUser(Long id, String username) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setAutoAccount(true);
        return user;
    }

    private FamilyUserNode binding(Long id, Long nodeId) {
        FamilyUserNode binding = new FamilyUserNode();
        binding.setId(id);
        binding.setFamilyId(FAMILY_ID);
        binding.setUserId(USER_ID);
        binding.setNodeId(nodeId);
        return binding;
    }

    private FamilyUserNode userBinding(Long userId, Long nodeId) {
        FamilyUserNode binding = new FamilyUserNode();
        binding.setId(userId);
        binding.setFamilyId(FAMILY_ID);
        binding.setUserId(userId);
        binding.setNodeId(nodeId);
        return binding;
    }

    private FamilyUserNode otherFamilyBinding(Long familyId, Long nodeId) {
        FamilyUserNode binding = new FamilyUserNode();
        binding.setId(nodeId);
        binding.setFamilyId(familyId);
        binding.setUserId(USER_ID);
        binding.setNodeId(nodeId);
        return binding;
    }

    private CrossFamilyLink link(Long id, Long srcFamilyId, Long srcNodeId, Long dstFamilyId, Long dstNodeId,
                                 NodeLinkSourceEnum source) {
        CrossFamilyLink link = new CrossFamilyLink();
        link.setId(id);
        link.setSrcFamilyId(srcFamilyId);
        link.setSrcNodeId(srcNodeId);
        link.setDstFamilyId(dstFamilyId);
        link.setDstNodeId(dstNodeId);
        link.setLinkType(NodeLinkTypeEnum.BLOOD.getCode());
        link.setSource(source.getCode());
        return link;
    }

    private FamilyMember member(Long id, Long userId) {
        FamilyMember member = new FamilyMember();
        member.setId(id);
        member.setFamilyId(FAMILY_ID);
        member.setUserId(userId);
        member.setRole(FamilyMemberRoleEnum.MEMBER.getCode());
        return member;
    }
}
