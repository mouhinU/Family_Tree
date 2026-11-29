package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.FamilyDTO;
import com.mouhin.family.tree.common.dto.MenuVO;
import com.mouhin.family.tree.common.enums.FamilySettingKeyEnum;
import com.mouhin.family.tree.common.enums.MenuKeyEnum;
import com.mouhin.family.tree.common.enums.RoleKeyEnum;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.Menu;
import com.mouhin.family.tree.domain.entity.RoleMenu;
import com.mouhin.family.tree.domain.repository.MenuRepository;
import com.mouhin.family.tree.domain.repository.RoleMenuRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 当前用户菜单应用服务单元测试
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@ExtendWith(MockitoExtension.class)
class MenuApplicationServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long FAMILY_ID = 11L;

    @Mock
    private MenuRepository menuRepository;
    @Mock
    private RoleMenuRepository roleMenuRepository;
    @Mock
    private FamilyApplicationService familyApplicationService;
    @Mock
    private FamilySettingApplicationService familySettingApplicationService;
    @Mock
    private PlatformAdminApplicationService platformAdminApplicationService;

    private MenuApplicationService service;
    private List<Menu> menus;

    @BeforeEach
    void setUp() {
        service = new MenuApplicationService(menuRepository, roleMenuRepository, familyApplicationService,
                familySettingApplicationService, platformAdminApplicationService);
        menus = new ArrayList<>(MenuKeyEnum.values().length);
        int order = 10;
        for (MenuKeyEnum key : MenuKeyEnum.values()) {
            Menu menu = new Menu();
            menu.setId((long) order);
            menu.setMenuKey(key.getCode());
            menu.setTitle(key.getCode());
            menu.setRequiredCapability(key.getCapability().getCode());
            menu.setEnabled(true);
            menu.setLocked(false);
            menu.setFamilyOverridable(true);
            menu.setOrderNo(order);
            menus.add(menu);
            order += 10;
        }
        lenient().when(menuRepository.findAllEnabled()).thenReturn(menus);
        lenient().when(platformAdminApplicationService.isPlatformAdmin(USER_ID)).thenReturn(false);
        lenient().when(familyApplicationService.getCurrentFamily(USER_ID)).thenReturn(family("OWNER"));
        lenient().when(familySettingApplicationService.isEnabled(FAMILY_ID, FamilySettingKeyEnum.DATA_EXPORT_ENABLED))
                .thenReturn(true);
        lenient().when(familySettingApplicationService.isEnabled(FAMILY_ID, FamilySettingKeyEnum.GEDCOM_IMPORT_ENABLED))
                .thenReturn(true);
    }

    @Test
    void rejectsMissingLoginBeforeResolvingRoles() {
        BusinessException exception = assertThrows(BusinessException.class, () -> service.listCurrentMenus(null));

        assertEquals("请先登录", exception.getMessage());
        verifyNoInteractions(familyApplicationService, roleMenuRepository, menuRepository);
    }

    @Test
    void memberReceivesEighteenDefaultMenusInDatabaseOrder() {
        when(familyApplicationService.getCurrentFamily(USER_ID)).thenReturn(family("MEMBER"));
        grantRoleMenus(RoleKeyEnum.FAMILY_MEMBER,
                Arrays.stream(MenuKeyEnum.values()).map(MenuKeyEnum::getCode)
                        .filter(key -> !excludedMemberMenus().contains(key)).toList());

        List<String> keys = menuKeys();

        assertEquals(18, keys.size());
        assertEquals(MenuKeyEnum.values().length - excludedMemberMenus().size() - 1, keys.size());
        assertFalse(keys.contains("GEDCOM_EXPORT"));
        assertFalse(keys.contains("GEDCOM_IMPORT"));
        assertFalse(keys.contains("OPERATION_LOG"));
        assertFalse(keys.contains("ADD_ROOT"));
        assertEquals(Arrays.stream(MenuKeyEnum.values())
                .filter(menu -> !excludedMemberMenus().contains(menu.getCode()))
                .filter(menu -> menu != MenuKeyEnum.ADMIN)
                .map(MenuKeyEnum::getCode).toList(), keys);
    }

    @Test
    void ownerReceivesAllMenusAndLazyFamilySettingsAreReadOnce() {
        grantAll(RoleKeyEnum.FAMILY_OWNER);

        List<String> keys = menuKeys();

        assertEquals(21, keys.size());
        assertEquals(List.of("HOME", "FAMILY_PORTAL", "FAMILY_SWITCH"), keys.subList(0, 3));
        verify(familySettingApplicationService, times(1))
                .isEnabled(FAMILY_ID, FamilySettingKeyEnum.DATA_EXPORT_ENABLED);
        verify(familySettingApplicationService, times(1))
                .isEnabled(FAMILY_ID, FamilySettingKeyEnum.GEDCOM_IMPORT_ENABLED);
    }

    @Test
    void familyAdminReceivesAllMenus() {
        when(familyApplicationService.getCurrentFamily(USER_ID)).thenReturn(family("ADMIN"));
        grantAll(RoleKeyEnum.FAMILY_ADMIN);

        assertEquals(21, menuKeys().size());
    }

    @Test
    void guestReceivesOnlyAccountEntriesAndSkipsFamilySettings() {
        when(familyApplicationService.getCurrentFamily(USER_ID)).thenReturn(null);
        grantRoleMenus(RoleKeyEnum.FAMILY_GUEST, List.of("HOME", "PROFILE", "FAMILY_SWITCH"));

        assertEquals(List.of("HOME", "FAMILY_SWITCH", "PROFILE"), menuKeys());
        verifyNoInteractions(familySettingApplicationService);
    }

    @Test
    void platformAdminReceivesOnlyGrantedPlatformMenuWithoutFamily() {
        when(familyApplicationService.getCurrentFamily(USER_ID)).thenReturn(null);
        when(platformAdminApplicationService.isPlatformAdmin(USER_ID)).thenReturn(true);
        grantRoleMenus(RoleKeyEnum.PLATFORM_ADMIN, List.of("ADMIN"));

        assertEquals(List.of("ADMIN"), menuKeys());
        verifyNoInteractions(familySettingApplicationService);
    }

    @Test
    void familyAndPlatformRolesAreUnioned() {
        when(familyApplicationService.getCurrentFamily(USER_ID)).thenReturn(family("MEMBER"));
        when(platformAdminApplicationService.isPlatformAdmin(USER_ID)).thenReturn(true);
        when(roleMenuRepository.findByRoleKeys(anyCollection())).thenAnswer(invocation -> {
            List<String> roles = invocation.getArgument(0);
            List<RoleMenu> grants = new ArrayList<>();
            for (MenuKeyEnum menu : MenuKeyEnum.values()) {
                if (roles.contains("FAMILY_MEMBER") && !excludedMemberMenus().contains(menu.getCode())) {
                    grants.add(grant("FAMILY_MEMBER", menu.getCode()));
                }
                if (roles.contains("PLATFORM_ADMIN") && menu == MenuKeyEnum.ADMIN) {
                    grants.add(grant("PLATFORM_ADMIN", menu.getCode()));
                }
            }
            return grants;
        });

        List<String> keys = menuKeys();

        assertEquals(19, keys.size());
        assertTrue(keys.contains("ADMIN"));
        verify(roleMenuRepository).findByRoleKeys(org.mockito.ArgumentMatchers.argThat(roles ->
                roles.size() == 2 && roles.contains("FAMILY_MEMBER") && roles.contains("PLATFORM_ADMIN")));
    }

    @Test
    void ungrantedMenuIsHidden() {
        when(roleMenuRepository.findByRoleKeys(anyCollection()))
                .thenReturn(List.of(grant("FAMILY_OWNER", "TIMELINE")));

        assertEquals(List.of("TIMELINE"), menuKeys());
    }

    @Test
    void unknownRoleUnknownMenuAndOverPrivilegedGrantFailClosed() {
        when(roleMenuRepository.findByRoleKeys(anyCollection())).thenReturn(List.of(
                grant("UNKNOWN_ROLE", "TIMELINE"),
                grant("FAMILY_OWNER", "UNKNOWN_MENU"),
                grant("FAMILY_OWNER", "ADMIN"),
                grant("FAMILY_OWNER", "PROFILE")));

        assertEquals(List.of("PROFILE"), menuKeys());
    }

    @Test
    void capabilityMismatchFailsClosed() {
        Menu menu = menus.stream().filter(item -> "TIMELINE".equals(item.getMenuKey())).findFirst().orElseThrow();
        menu.setRequiredCapability("PLATFORM_ADMIN");
        when(roleMenuRepository.findByRoleKeys(anyCollection()))
                .thenReturn(List.of(grant("FAMILY_OWNER", "TIMELINE")));

        assertTrue(menuKeys().isEmpty());
    }

    @Test
    void disabledFamilySwitchesHideExportsAndImport() {
        grantAll(RoleKeyEnum.FAMILY_OWNER);
        when(familySettingApplicationService.isEnabled(FAMILY_ID, FamilySettingKeyEnum.DATA_EXPORT_ENABLED))
                .thenReturn(false);
        when(familySettingApplicationService.isEnabled(FAMILY_ID, FamilySettingKeyEnum.GEDCOM_IMPORT_ENABLED))
                .thenReturn(false);

        List<String> keys = menuKeys();

        assertEquals(18, keys.size());
        assertFalse(keys.contains("EXPORT_PDF"));
        assertFalse(keys.contains("GEDCOM_EXPORT"));
        assertFalse(keys.contains("GEDCOM_IMPORT"));
    }

    @Test
    void unknownFamilyRoleFailsClosedEvenWithFamilyMenusGranted() {
        when(familyApplicationService.getCurrentFamily(USER_ID)).thenReturn(family("ROOT"));

        BusinessException exception = assertThrows(BusinessException.class, () -> service.listCurrentMenus(USER_ID));

        assertEquals("当前账号角色异常，无法加载菜单", exception.getMessage());
    }

    @Test
    void unknownFamilyRoleStillAllowsPlatformAxis() {
        when(familyApplicationService.getCurrentFamily(USER_ID)).thenReturn(family("ROOT"));
        when(platformAdminApplicationService.isPlatformAdmin(USER_ID)).thenReturn(true);
        when(roleMenuRepository.findByRoleKeys(anyCollection()))
                .thenReturn(List.of(grant("PLATFORM_ADMIN", "ADMIN"), grant("FAMILY_OWNER", "TIMELINE")));

        assertEquals(List.of("ADMIN"), menuKeys());
    }

    @Test
    void blankFamilyRoleFailsClosed() {
        when(familyApplicationService.getCurrentFamily(USER_ID)).thenReturn(family(" "));

        assertThrows(BusinessException.class, () -> service.listCurrentMenus(USER_ID));
    }

    @Test
    void missingFamilyIdDoesNotResolveFamilySettings() {
        FamilyDTO family = family("OWNER");
        family.setId(null);
        when(familyApplicationService.getCurrentFamily(USER_ID)).thenReturn(family);
        grantAll(RoleKeyEnum.FAMILY_OWNER);

        assertEquals(21, menuKeys().size());
        verifyNoInteractions(familySettingApplicationService);
    }

    private FamilyDTO family(String role) {
        FamilyDTO family = new FamilyDTO();
        family.setId(FAMILY_ID);
        family.setCurrentRole(role);
        return family;
    }

    private void grantAll(RoleKeyEnum role) {
        grantRoleMenus(role, Arrays.stream(MenuKeyEnum.values()).map(MenuKeyEnum::getCode).toList());
    }

    private void grantRoleMenus(RoleKeyEnum role, List<String> allowed) {
        Set<String> allowedKeys = Set.copyOf(allowed);
        when(roleMenuRepository.findByRoleKeys(anyList())).thenReturn(Arrays.stream(MenuKeyEnum.values())
                .filter(menu -> allowedKeys.contains(menu.getCode()))
                .map(menu -> grant(role.getCode(), menu.getCode()))
                .toList());
    }

    private RoleMenu grant(String role, String menu) {
        RoleMenu grant = new RoleMenu();
        grant.setRoleKey(role);
        grant.setMenuKey(menu);
        return grant;
    }

    private List<String> menuKeys() {
        return service.listCurrentMenus(USER_ID).stream().map(MenuVO::getMenuKey).collect(Collectors.toList());
    }

    private List<String> excludedMemberMenus() {
        return List.of("GEDCOM_EXPORT", "GEDCOM_IMPORT", "OPERATION_LOG");
    }
}
