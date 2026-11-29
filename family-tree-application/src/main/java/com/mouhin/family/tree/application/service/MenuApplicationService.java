package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.FamilyDTO;
import com.mouhin.family.tree.common.dto.MenuVO;
import com.mouhin.family.tree.common.enums.FamilySettingKeyEnum;
import com.mouhin.family.tree.common.enums.MenuCapabilityEnum;
import com.mouhin.family.tree.common.enums.MenuKeyEnum;
import com.mouhin.family.tree.common.enums.RoleKeyEnum;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.Menu;
import com.mouhin.family.tree.domain.entity.RoleMenu;
import com.mouhin.family.tree.domain.repository.MenuRepository;
import com.mouhin.family.tree.domain.repository.RoleMenuRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 当前用户菜单应用服务
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Service
public class MenuApplicationService {

    private static final Logger logger = LoggerFactory.getLogger(MenuApplicationService.class);

    private final MenuRepository menuRepository;
    private final RoleMenuRepository roleMenuRepository;
    private final FamilyApplicationService familyApplicationService;
    private final FamilySettingApplicationService familySettingApplicationService;
    private final PlatformAdminApplicationService platformAdminApplicationService;

    public MenuApplicationService(MenuRepository menuRepository,
                                  RoleMenuRepository roleMenuRepository,
                                  FamilyApplicationService familyApplicationService,
                                  FamilySettingApplicationService familySettingApplicationService,
                                  PlatformAdminApplicationService platformAdminApplicationService) {
        this.menuRepository = menuRepository;
        this.roleMenuRepository = roleMenuRepository;
        this.familyApplicationService = familyApplicationService;
        this.familySettingApplicationService = familySettingApplicationService;
        this.platformAdminApplicationService = platformAdminApplicationService;
    }

    /**
     * 查询当前登录用户可见菜单
     *
     * @param userId 当前用户ID
     * @return 按菜单顺序排列的可见菜单
     */
    public List<MenuVO> listCurrentMenus(Long userId) {
        if (userId == null) {
            throw new BusinessException("请先登录");
        }
        FamilyDTO family = familyApplicationService.getCurrentFamily(userId);
        Set<RoleKeyEnum> roles = resolveRoles(userId, family);
        Set<String> grantedMenuKeys = resolveGrantedMenuKeys(roles);
        boolean familySettingsResolved = false;
        boolean dataExportEnabled = false;
        boolean gedcomImportEnabled = false;
        List<MenuVO> result = new ArrayList<>(grantedMenuKeys.size());
        for (Menu menu : menuRepository.findAllEnabled()) {
            MenuKeyEnum menuKey = MenuKeyEnum.findByCode(menu.getMenuKey()).orElse(null);
            if (menuKey == null) {
                logger.warn("Skip menu with unknown key: {}", menu.getMenuKey());
                continue;
            }
            if (!grantedMenuKeys.contains(menuKey.getCode())) {
                continue;
            }
            if (!menuKey.getCapability().getCode().equals(menu.getRequiredCapability())) {
                logger.warn("Skip menu with mismatched capability, key: {}, database: {}, code: {}",
                        menuKey.getCode(), menu.getRequiredCapability(), menuKey.getCapability().getCode());
                continue;
            }
            if (!isAllowedByAnyRole(menuKey.getCapability(), roles)) {
                logger.warn("Skip menu without capable role grant, key: {}", menuKey.getCode());
                continue;
            }
            if (!isFamilyMenu(menuKey) || family == null || family.getId() == null) {
                result.add(toVO(menu));
                continue;
            }
            if (!familySettingsResolved) {
                dataExportEnabled = familySettingApplicationService.isEnabled(
                        family.getId(), FamilySettingKeyEnum.DATA_EXPORT_ENABLED);
                gedcomImportEnabled = familySettingApplicationService.isEnabled(
                        family.getId(), FamilySettingKeyEnum.GEDCOM_IMPORT_ENABLED);
                familySettingsResolved = true;
            }
            if (isExportMenu(menuKey) && !dataExportEnabled) {
                continue;
            }
            if (menuKey == MenuKeyEnum.GEDCOM_IMPORT && !gedcomImportEnabled) {
                continue;
            }
            result.add(toVO(menu));
        }
        return result;
    }

    private Set<RoleKeyEnum> resolveRoles(Long userId, FamilyDTO family) {
        Set<RoleKeyEnum> roles = EnumSet.noneOf(RoleKeyEnum.class);
        if (family == null) {
            roles.add(RoleKeyEnum.FAMILY_GUEST);
        } else {
            if (family.getCurrentRole() == null || family.getCurrentRole().isBlank()) {
                logger.warn("Missing family role for current menu, userId: {}", userId);
            } else {
                try {
                    roles.add(RoleKeyEnum.fromFamilyRole(family.getCurrentRole()));
                } catch (IllegalArgumentException ex) {
                    logger.warn("Unknown family role for current menu, userId: {}, role: {}",
                            userId, family.getCurrentRole());
                }
            }
        }
        if (platformAdminApplicationService.isPlatformAdmin(userId)) {
            roles.add(RoleKeyEnum.PLATFORM_ADMIN);
        }
        if (roles.isEmpty()) {
            throw new BusinessException("当前账号角色异常，无法加载菜单");
        }
        return roles;
    }

    private Set<String> resolveGrantedMenuKeys(Set<RoleKeyEnum> roles) {
        List<String> roleKeys = roles.stream().map(RoleKeyEnum::getCode).toList();
        Set<String> granted = new HashSet<>(MenuKeyEnum.values().length);
        for (RoleMenu grant : roleMenuRepository.findByRoleKeys(roleKeys)) {
            RoleKeyEnum role = RoleKeyEnum.findByCode(grant.getRoleKey()).orElse(null);
            if (role == null) {
                logger.warn("Skip role menu grant with unknown role: {}", grant.getRoleKey());
                continue;
            }
            MenuKeyEnum menu = MenuKeyEnum.findByCode(grant.getMenuKey()).orElse(null);
            if (menu == null) {
                logger.warn("Skip role menu grant with unknown menu, role: {}", grant.getRoleKey());
                continue;
            }
            if (!menu.getCapability().allows(role)) {
                logger.warn("Skip over-privileged role menu grant, role: {}, menu: {}",
                        role.getCode(), menu.getCode());
                continue;
            }
            granted.add(menu.getCode());
        }
        return granted;
    }

    private boolean isAllowedByAnyRole(MenuCapabilityEnum capability, Set<RoleKeyEnum> roles) {
        for (RoleKeyEnum role : roles) {
            if (capability.allows(role)) {
                return true;
            }
        }
        return false;
    }

    private boolean isFamilyMenu(MenuKeyEnum menuKey) {
        return menuKey.getCapability() != MenuCapabilityEnum.ACCOUNT
                && menuKey.getCapability() != MenuCapabilityEnum.PLATFORM_ADMIN;
    }

    private boolean isExportMenu(MenuKeyEnum menuKey) {
        return menuKey == MenuKeyEnum.EXPORT_PDF || menuKey == MenuKeyEnum.GEDCOM_EXPORT;
    }

    private MenuVO toVO(Menu menu) {
        MenuVO vo = new MenuVO();
        vo.setMenuKey(menu.getMenuKey());
        vo.setTitle(menu.getTitle());
        vo.setIcon(menu.getIcon());
        vo.setGroupKey(menu.getGroupKey());
        vo.setRequiredCapability(menu.getRequiredCapability());
        vo.setEnabled(menu.getEnabled());
        vo.setLocked(menu.getLocked());
        vo.setDisableReason(menu.getDisableReason());
        vo.setFamilyOverridable(menu.getFamilyOverridable());
        vo.setOrderNo(menu.getOrderNo());
        return vo;
    }
}
