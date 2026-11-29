package com.mouhin.family.tree.web.controller.admin;

import com.mouhin.family.tree.application.service.RoleMenuApplicationService;
import com.mouhin.family.tree.common.dto.MenuVO;
import com.mouhin.family.tree.common.result.Result;
import com.mouhin.family.tree.common.dto.RoleMenuActionDTO;
import com.mouhin.family.tree.common.dto.RoleMenuSaveDTO;
import com.mouhin.family.tree.common.dto.RoleMenuVO;
import com.mouhin.family.tree.common.dto.RoleVO;
import com.mouhin.family.tree.web.controller.BaseController;
import com.mouhin.family.tree.web.security.RequireSystemAdmin;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台角色菜单管理控制器
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@RestController
@RequestMapping("/api/admin")
public class AdminMenuController extends BaseController {

    private final RoleMenuApplicationService roleMenuApplicationService;

    public AdminMenuController(RoleMenuApplicationService roleMenuApplicationService) {
        this.roleMenuApplicationService = roleMenuApplicationService;
    }

    /**
     * 查询菜单目录
     *
     * @return 全部菜单
     */
    @GetMapping("/menus")
    @RequireSystemAdmin
    public Result<List<MenuVO>> listMenus() {
        return Result.success(roleMenuApplicationService.listMenus());
    }

    /**
     * 查询角色字典
     *
     * @return 角色列表
     */
    @GetMapping("/roles")
    @RequireSystemAdmin
    public Result<List<RoleVO>> listRoles() {
        return Result.success(roleMenuApplicationService.listRoles());
    }

    /**
     * 查询角色菜单授权
     *
     * @param roleKey 角色标识
     * @return 角色授权
     */
    @GetMapping("/role-menu")
    @RequireSystemAdmin
    public Result<RoleMenuVO> getRoleMenu(@RequestParam String roleKey) {
        return Result.success(roleMenuApplicationService.getRoleMenu(roleKey));
    }

    /**
     * 保存角色菜单授权
     *
     * @param dto      授权请求
     * @param session  HTTP 会话
     * @param request  HTTP 请求
     * @return 空结果
     */
    @PostMapping("/role-menu/save")
    @RequireSystemAdmin
    public Result<Void> saveRoleMenu(@Valid @RequestBody RoleMenuSaveDTO dto,
                                     HttpSession session,
                                     HttpServletRequest request) {
        roleMenuApplicationService.saveRoleMenu(dto, getCurrentUserId(session), getClientIp(request));
        return Result.success();
    }

    /**
     * 恢复角色默认菜单授权
     *
     * @param dto      恢复请求
     * @param session  HTTP 会话
     * @param request  HTTP 请求
     * @return 空结果
     */
    @PostMapping("/role-menu/reset-default")
    @RequireSystemAdmin
    public Result<Void> resetDefault(@Valid @RequestBody RoleMenuActionDTO dto,
                                     HttpSession session,
                                     HttpServletRequest request) {
        roleMenuApplicationService.resetDefault(dto, getCurrentUserId(session), getClientIp(request));
        return Result.success();
    }
}
