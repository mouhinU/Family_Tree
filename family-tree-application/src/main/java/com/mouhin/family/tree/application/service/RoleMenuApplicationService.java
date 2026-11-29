package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.MenuVO;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 平台角色菜单应用服务
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Service
public class RoleMenuApplicationService {

    private static final String OPERATION_TYPE_SAVE = "PLATFORM_ROLE_MENU_SAVE";
    private static final String OPERATION_TYPE_RESET = "PLATFORM_ROLE_MENU_RESET";
    private static final String TARGET_TYPE_ROLE_MENU = "ROLE_MENU";

    private final RoleRepository roleRepository;
    private final MenuRepository menuRepository;
    private final RoleMenuRepository roleMenuRepository;
    private final UserRepository userRepository;
    private final RoleMenuDomainService roleMenuDomainService;
    private final PlatformAdminApplicationService platformAdminApplicationService;
    private final ApplicationEventPublisher eventPublisher;

    public RoleMenuApplicationService(RoleRepository roleRepository,
                                      MenuRepository menuRepository,
                                      RoleMenuRepository roleMenuRepository,
                                      UserRepository userRepository,
                                      RoleMenuDomainService roleMenuDomainService,
                                      PlatformAdminApplicationService platformAdminApplicationService,
                                      ApplicationEventPublisher eventPublisher) {
        this.roleRepository = roleRepository;
        this.menuRepository = menuRepository;
        this.roleMenuRepository = roleMenuRepository;
        this.userRepository = userRepository;
        this.roleMenuDomainService = roleMenuDomainService;
        this.platformAdminApplicationService = platformAdminApplicationService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 查询平台菜单目录
     *
     * @return 全部菜单，含停用项
     */
    public List<MenuVO> listMenus() {
        List<MenuVO> result = new ArrayList<>(MenuKeyEnum.values().length);
        for (Menu menu : menuRepository.findAll()) {
            result.add(toMenuVO(menu));
        }
        return result;
    }

    /**
     * 查询角色字典
     *
     * @return 角色列表
     */
    public List<RoleVO> listRoles() {
        List<RoleVO> result = new ArrayList<>(RoleKeyEnum.values().length);
        for (Role role : roleRepository.findAll()) {
            RoleVO vo = new RoleVO();
            vo.setRoleKey(role.getRoleKey());
            vo.setRoleName(role.getRoleName());
            vo.setScopeType(role.getScopeType());
            vo.setRoleWeight(role.getRoleWeight());
            vo.setRemark(role.getRemark());
            result.add(vo);
        }
        return result;
    }

    /**
     * 查询角色当前授权
     *
     * @param roleKey 角色标识
     * @return 角色授权视图
     */
    public RoleMenuVO getRoleMenu(String roleKey) {
        Role role = requireRole(roleKey);
        RoleMenuVO vo = new RoleMenuVO();
        vo.setRoleKey(role.getRoleKey());
        vo.setRoleName(role.getRoleName());
        for (RoleMenu grant : roleMenuRepository.findByRoleKey(role.getRoleKey())) {
            if (MenuKeyEnum.findByCode(grant.getMenuKey()).isPresent()) {
                vo.getMenuKeys().add(grant.getMenuKey());
            }
        }
        return vo;
    }

    /**
     * 全量替换角色菜单授权
     *
     * @param dto         保存请求
     * @param operatorId  操作人ID
     * @param ipAddress   客户端IP
     */
    @Transactional(rollbackFor = Exception.class)
    public void saveRoleMenu(RoleMenuSaveDTO dto, Long operatorId, String ipAddress) {
        User operator = requirePlatformAdmin(operatorId);
        Role role = roleRepository.findByKeyForUpdate(normalizeRoleKey(dto.getRoleKey()));
        if (role == null) {
            throw new BusinessException("角色不存在");
        }
        RoleKeyEnum roleKey = RoleKeyEnum.findByCode(role.getRoleKey())
                .orElseThrow(() -> new BusinessException("角色标识不在代码目录中"));
        List<MenuKeyEnum> menuKeys = validateMenuKeys(dto.getMenuKeys(), roleKey);
        replaceGrants(role, menuKeys);
        String description = "更新角色 " + role.getRoleName() + " 的菜单授权，共 " + menuKeys.size() + " 项";
        eventPublisher.publishEvent(OperationPerformedEvent.of(
                operator.getId(), operator.getUsername(), OPERATION_TYPE_SAVE, description,
                TARGET_TYPE_ROLE_MENU, role.getId(), null, ipAddress));
    }

    /**
     * 恢复角色默认菜单授权
     *
     * @param dto        恢复请求
     * @param operatorId 操作人ID
     * @param ipAddress  客户端IP
     */
    @Transactional(rollbackFor = Exception.class)
    public void resetDefault(RoleMenuActionDTO dto, Long operatorId, String ipAddress) {
        User operator = requirePlatformAdmin(operatorId);
        Role role = roleRepository.findByKeyForUpdate(normalizeRoleKey(dto.getRoleKey()));
        if (role == null) {
            throw new BusinessException("角色不存在");
        }
        RoleKeyEnum roleKey = RoleKeyEnum.findByCode(role.getRoleKey())
                .orElseThrow(() -> new BusinessException("角色标识不在代码目录中"));
        List<MenuKeyEnum> menuKeys = validateMenuKeys(
                roleMenuDomainService.defaultMenus(roleKey).stream().map(MenuKeyEnum::getCode).toList(), roleKey);
        replaceGrants(role, menuKeys);
        String description = "恢复角色 " + role.getRoleName() + " 的默认菜单授权，共 " + menuKeys.size() + " 项";
        eventPublisher.publishEvent(OperationPerformedEvent.of(
                operator.getId(), operator.getUsername(), OPERATION_TYPE_RESET, description,
                TARGET_TYPE_ROLE_MENU, role.getId(), null, ipAddress));
    }

    private Role requireRole(String roleKeyValue) {
        String roleKey = normalizeRoleKey(roleKeyValue);
        Role role = roleRepository.findByKey(roleKey);
        if (role == null) {
            throw new BusinessException("角色不存在");
        }
        return role;
    }

    private User requirePlatformAdmin(Long operatorId) {
        if (!platformAdminApplicationService.isPlatformAdmin(operatorId)) {
            throw new BusinessException("无平台管理权限");
        }
        User operator = userRepository.findById(operatorId);
        if (operator == null) {
            throw new BusinessException("操作账号不存在");
        }
        return operator;
    }

    private String normalizeRoleKey(String roleKey) {
        if (roleKey == null || roleKey.isBlank()) {
            throw new BusinessException("角色标识不能为空");
        }
        return roleKey.trim();
    }

    private List<MenuKeyEnum> validateMenuKeys(List<String> requestedKeys, RoleKeyEnum roleKey) {
        List<String> keys = requestedKeys == null ? List.of() : requestedKeys;
        Set<String> uniqueKeys = new HashSet<>(keys.size());
        List<MenuKeyEnum> result = new ArrayList<>(keys.size());
        List<Menu> menus = menuRepository.findAll();
        Map<String, Menu> menuMap = new HashMap<>(menus.size());
        for (Menu menu : menus) {
            menuMap.put(menu.getMenuKey(), menu);
        }
        for (String requestedKey : keys) {
            if (requestedKey == null || requestedKey.isBlank()) {
                throw new BusinessException("菜单标识不能为空");
            }
            String key = requestedKey.trim();
            if (!uniqueKeys.add(key)) {
                throw new BusinessException("菜单不能重复：" + key);
            }
            MenuKeyEnum menuKey = MenuKeyEnum.findByCode(key)
                    .orElseThrow(() -> new BusinessException("未知菜单：" + key));
            Menu menu = menuMap.get(key);
            if (menu == null) {
                throw new BusinessException("菜单不存在：" + key);
            }
            if (!menuKey.getCapability().allows(roleKey)) {
                throw new BusinessException("角色 " + roleKey.getCode() + " 无权访问菜单 " + key);
            }
            result.add(menuKey);
        }
        if (roleKey != RoleKeyEnum.PLATFORM_ADMIN) {
            for (Menu menu : menus) {
                if (Boolean.TRUE.equals(menu.getLocked()) && !uniqueKeys.contains(menu.getMenuKey())) {
                    throw new BusinessException("锁定菜单不能移除：" + menu.getMenuKey());
                }
            }
        }
        return result;
    }

    private void replaceGrants(Role role, List<MenuKeyEnum> menuKeys) {
        roleMenuRepository.removeByRoleKey(role.getRoleKey());
        LocalDateTime now = LocalDateTime.now();
        for (MenuKeyEnum menuKey : menuKeys) {
            RoleMenu grant = new RoleMenu();
            grant.setRoleKey(role.getRoleKey());
            grant.setMenuKey(menuKey.getCode());
            grant.setCreateTime(now);
            grant.setUpdateTime(now);
            roleMenuRepository.save(grant);
        }
    }

    private MenuVO toMenuVO(Menu menu) {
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
