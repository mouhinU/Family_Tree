package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.RoleMenuActionDTO;
import com.mouhin.family.tree.common.dto.RoleMenuSaveDTO;
import com.mouhin.family.tree.common.dto.RoleMenuVO;
import com.mouhin.family.tree.common.dto.RoleVO;
import com.mouhin.family.tree.common.enums.MenuKeyEnum;
import com.mouhin.family.tree.common.enums.RoleKeyEnum;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.Menu;
import com.mouhin.family.tree.domain.entity.Role;
import com.mouhin.family.tree.domain.entity.RoleMenu;
import com.mouhin.family.tree.domain.entity.User;
import com.mouhin.family.tree.domain.event.OperationPerformedEvent;
import com.mouhin.family.tree.domain.repository.MenuRepository;
import com.mouhin.family.tree.domain.repository.RoleMenuRepository;
import com.mouhin.family.tree.domain.repository.RoleRepository;
import com.mouhin.family.tree.domain.repository.UserRepository;
import com.mouhin.family.tree.domain.service.RoleMenuDomainService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 平台角色菜单应用服务单元测试
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@ExtendWith(MockitoExtension.class)
class RoleMenuApplicationServiceTest {

    private static final Long OPERATOR_ID = 9L;
    private static final String IP_ADDRESS = "127.0.0.1";

    @Mock
    private RoleRepository roleRepository;
    @Mock
    private MenuRepository menuRepository;
    @Mock
    private RoleMenuRepository roleMenuRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PlatformAdminApplicationService platformAdminApplicationService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private RoleMenuApplicationService service;
    private List<Menu> menus;

    @BeforeEach
    void setUp() {
        service = new RoleMenuApplicationService(roleRepository, menuRepository, roleMenuRepository,
                userRepository, new RoleMenuDomainService(), platformAdminApplicationService, eventPublisher);
        menus = new ArrayList<>(MenuKeyEnum.values().length);
        int order = 10;
        for (MenuKeyEnum key : MenuKeyEnum.values()) {
            Menu menu = new Menu();
            menu.setId((long) order);
            menu.setMenuKey(key.getCode());
            menu.setTitle(key.getCode());
            menu.setRequiredCapability(key.getCapability().getCode());
            menu.setEnabled(true);
            menu.setLocked(key == MenuKeyEnum.HOME || key == MenuKeyEnum.PROFILE
                    || key == MenuKeyEnum.FAMILY_SWITCH);
            menu.setOrderNo(order);
            menus.add(menu);
            order += 10;
        }
    }

    @Test
    void listMenusAndRolesDelegateToRepositories() {
        when(menuRepository.findAll()).thenReturn(menus);
        Role role = role(RoleKeyEnum.FAMILY_OWNER);
        when(roleRepository.findAll()).thenReturn(List.of(role));

        assertEquals(23, service.listMenus().size());
        List<RoleVO> roles = service.listRoles();

        assertEquals(1, roles.size());
        assertEquals("FAMILY_OWNER", roles.get(0).getRoleKey());
        assertEquals(40, roles.get(0).getRoleWeight());
    }

    @Test
    void getRoleMenuKeepsOnlyKnownMenuKeys() {
        Role role = role(RoleKeyEnum.FAMILY_MEMBER);
        when(roleRepository.findByKey("FAMILY_MEMBER")).thenReturn(role);
        when(roleMenuRepository.findByRoleKey("FAMILY_MEMBER")).thenReturn(List.of(
                grant("TIMELINE"), grant("UNKNOWN_MENU")));

        RoleMenuVO result = service.getRoleMenu(" FAMILY_MEMBER ");

        assertEquals("FAMILY_MEMBER", result.getRoleKey());
        assertEquals(List.of("TIMELINE"), result.getMenuKeys());
    }

    @Test
    void getRoleMenuRejectsMissingRole() {
        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.getRoleMenu("FAMILY_MEMBER"));

        assertEquals("角色不存在", exception.getMessage());
    }

    @Test
    void writeRejectsNonPlatformAdminBeforeTouchingRole() {
        RoleMenuSaveDTO dto = save("FAMILY_OWNER", List.of());

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.saveRoleMenu(dto, OPERATOR_ID, IP_ADDRESS));

        assertEquals("无平台管理权限", exception.getMessage());
        verifyNoInteractions(roleRepository, menuRepository, roleMenuRepository, userRepository, eventPublisher);
    }

    @Test
    void saveLocksRoleAndReplacesAllGrantsInOrder() {
        prepareWrite(RoleKeyEnum.FAMILY_OWNER);
        when(roleRepository.findByKeyForUpdate("FAMILY_OWNER")).thenReturn(role(RoleKeyEnum.FAMILY_OWNER));
        RoleMenuSaveDTO dto = save(" FAMILY_OWNER ", lockedKeysWith("TIMELINE", "MESSAGE"));

        service.saveRoleMenu(dto, OPERATOR_ID, IP_ADDRESS);

        verify(roleRepository).findByKeyForUpdate("FAMILY_OWNER");
        InOrder writes = inOrder(roleMenuRepository);
        writes.verify(roleMenuRepository).removeByRoleKey("FAMILY_OWNER");
        ArgumentCaptor<RoleMenu> captor = ArgumentCaptor.forClass(RoleMenu.class);
        writes.verify(roleMenuRepository, times(5)).save(captor.capture());
        assertEquals(List.of("HOME", "PROFILE", "FAMILY_SWITCH", "TIMELINE", "MESSAGE"),
                captor.getAllValues().stream().map(RoleMenu::getMenuKey).toList());
        assertTrue(captor.getAllValues().stream().allMatch(item -> item.getCreateTime() != null
                && item.getUpdateTime() != null));
        assertAudit("PLATFORM_ROLE_MENU_SAVE", 5L);
    }

    @Test
    void saveRejectsDuplicateMenu() {
        prepareWrite(RoleKeyEnum.FAMILY_OWNER);
        when(roleRepository.findByKeyForUpdate("FAMILY_OWNER")).thenReturn(role(RoleKeyEnum.FAMILY_OWNER));
        RoleMenuSaveDTO dto = save("FAMILY_OWNER", lockedKeysWith("TIMELINE", "TIMELINE"));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.saveRoleMenu(dto, OPERATOR_ID, IP_ADDRESS));

        assertEquals("菜单不能重复：TIMELINE", exception.getMessage());
        verify(roleMenuRepository, never()).removeByRoleKey(any());
    }

    @Test
    void saveRejectsUnknownMenu() {
        prepareWrite(RoleKeyEnum.FAMILY_OWNER);
        when(roleRepository.findByKeyForUpdate("FAMILY_OWNER")).thenReturn(role(RoleKeyEnum.FAMILY_OWNER));
        RoleMenuSaveDTO dto = save("FAMILY_OWNER", lockedKeysWith("UNKNOWN_MENU"));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.saveRoleMenu(dto, OPERATOR_ID, IP_ADDRESS));

        assertEquals("未知菜单：UNKNOWN_MENU", exception.getMessage());
    }

    @Test
    void saveRejectsMenuMissingFromDatabase() {
        prepareWrite(RoleKeyEnum.FAMILY_OWNER);
        when(roleRepository.findByKeyForUpdate("FAMILY_OWNER")).thenReturn(role(RoleKeyEnum.FAMILY_OWNER));
        menus.removeIf(menu -> "TIMELINE".equals(menu.getMenuKey()));
        RoleMenuSaveDTO dto = save("FAMILY_OWNER", lockedKeysWith("TIMELINE"));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.saveRoleMenu(dto, OPERATOR_ID, IP_ADDRESS));

        assertEquals("菜单不存在：TIMELINE", exception.getMessage());
    }

    @Test
    void saveRejectsCapabilityEscalation() {
        prepareWrite(RoleKeyEnum.FAMILY_MEMBER);
        when(roleRepository.findByKeyForUpdate("FAMILY_MEMBER")).thenReturn(role(RoleKeyEnum.FAMILY_MEMBER));
        RoleMenuSaveDTO dto = save("FAMILY_MEMBER", lockedKeysWith("ADMIN"));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.saveRoleMenu(dto, OPERATOR_ID, IP_ADDRESS));

        assertEquals("角色 FAMILY_MEMBER 无权访问菜单 ADMIN", exception.getMessage());
    }

    @Test
    void saveRejectsRemovingLockedMenu() {
        prepareWrite(RoleKeyEnum.FAMILY_OWNER);
        when(roleRepository.findByKeyForUpdate("FAMILY_OWNER")).thenReturn(role(RoleKeyEnum.FAMILY_OWNER));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.saveRoleMenu(save("FAMILY_OWNER", List.of("TIMELINE")), OPERATOR_ID, IP_ADDRESS));

        assertEquals("锁定菜单不能移除：PROFILE", exception.getMessage());
        verify(roleMenuRepository, never()).removeByRoleKey(any());
    }

    @Test
    void platformAdminCanSaveEmptyGrantWithoutAccountLocks() {
        prepareWrite(RoleKeyEnum.PLATFORM_ADMIN);
        when(roleRepository.findByKeyForUpdate("PLATFORM_ADMIN")).thenReturn(role(RoleKeyEnum.PLATFORM_ADMIN));

        service.saveRoleMenu(save("PLATFORM_ADMIN", null), OPERATOR_ID, IP_ADDRESS);

        verify(roleMenuRepository).removeByRoleKey("PLATFORM_ADMIN");
        verify(roleMenuRepository, never()).save(any());
        assertAudit("PLATFORM_ROLE_MENU_SAVE", 0L);
    }

    @Test
    void resetRestoresDefaultMenusAndPublishesAudit() {
        prepareWrite(RoleKeyEnum.FAMILY_MEMBER);
        when(roleRepository.findByKeyForUpdate("FAMILY_MEMBER")).thenReturn(role(RoleKeyEnum.FAMILY_MEMBER));
        RoleMenuActionDTO dto = new RoleMenuActionDTO();
        dto.setRoleKey("FAMILY_MEMBER");

        service.resetDefault(dto, OPERATOR_ID, IP_ADDRESS);

        ArgumentCaptor<RoleMenu> captor = ArgumentCaptor.forClass(RoleMenu.class);
        verify(roleMenuRepository, times(18)).save(captor.capture());
        assertEquals(18, captor.getAllValues().stream().map(RoleMenu::getMenuKey).distinct().count());
        assertAudit("PLATFORM_ROLE_MENU_RESET", 18L);
    }

    @Test
    void resetRejectsUnknownDatabaseRole() {
        prepareWrite(null);
        when(roleRepository.findByKeyForUpdate("FAMILY_OWNER")).thenReturn(null);
        RoleMenuActionDTO dto = new RoleMenuActionDTO();
        dto.setRoleKey("FAMILY_OWNER");

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.resetDefault(dto, OPERATOR_ID, IP_ADDRESS));

        assertEquals("角色不存在", exception.getMessage());
        verifyNoInteractions(roleMenuRepository, eventPublisher);
    }

    @Test
    void writeMethodsDeclareExceptionRollback() throws NoSuchMethodException {
        Transactional save = RoleMenuApplicationService.class
                .getMethod("saveRoleMenu", RoleMenuSaveDTO.class, Long.class, String.class)
                .getAnnotation(Transactional.class);
        Transactional reset = RoleMenuApplicationService.class
                .getMethod("resetDefault", RoleMenuActionDTO.class, Long.class, String.class)
                .getAnnotation(Transactional.class);

        assertNotNull(save);
        assertNotNull(reset);
        assertTrue(Arrays.equals(save.rollbackFor(), new Class<?>[]{Exception.class}));
        assertTrue(Arrays.equals(reset.rollbackFor(), new Class<?>[]{Exception.class}));
    }

    private void prepareWrite(RoleKeyEnum roleKey) {
        when(platformAdminApplicationService.isPlatformAdmin(OPERATOR_ID)).thenReturn(true);
        User operator = new User();
        operator.setId(OPERATOR_ID);
        operator.setUsername("admin");
        when(userRepository.findById(OPERATOR_ID)).thenReturn(operator);
        if (roleKey != null) {
            when(menuRepository.findAll()).thenReturn(menus);
        }
    }

    private Role role(RoleKeyEnum key) {
        Role role = new Role();
        role.setId(3L);
        role.setRoleKey(key.getCode());
        role.setRoleName(key.getCode());
        role.setScopeType(key.getCode());
        role.setRoleWeight(40);
        return role;
    }

    private RoleMenuSaveDTO save(String roleKey, List<String> keys) {
        RoleMenuSaveDTO dto = new RoleMenuSaveDTO();
        dto.setRoleKey(roleKey);
        dto.setMenuKeys(keys);
        return dto;
    }

    private List<String> lockedKeysWith(String... extra) {
        List<String> keys = new ArrayList<>(List.of("HOME", "PROFILE", "FAMILY_SWITCH"));
        keys.addAll(Arrays.asList(extra));
        return keys;
    }

    private RoleMenu grant(String menuKey) {
        RoleMenu grant = new RoleMenu();
        grant.setRoleKey("FAMILY_MEMBER");
        grant.setMenuKey(menuKey);
        return grant;
    }

    private void assertAudit(String operationType, long menuCount) {
        ArgumentCaptor<OperationPerformedEvent> captor = ArgumentCaptor.forClass(OperationPerformedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        OperationPerformedEvent event = captor.getValue();
        assertEquals(OPERATOR_ID, event.userId());
        assertEquals("admin", event.username());
        assertEquals(operationType, event.operationType());
        assertEquals("ROLE_MENU", event.targetType());
        assertEquals(3L, event.targetId());
        assertNull(event.familyId());
        assertEquals(IP_ADDRESS, event.ipAddress());
        assertTrue(event.operationDesc().contains("共 " + menuCount + " 项"));
        assertNotNull(event.occurredOn());
    }
}
