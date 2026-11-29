package com.mouhin.family.tree.web.controller;

import com.mouhin.family.tree.application.service.MenuApplicationService;
import com.mouhin.family.tree.common.dto.MenuVO;
import com.mouhin.family.tree.common.result.Result;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 当前用户菜单控制器
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@RestController
@RequestMapping("/api/menu")
public class MenuController extends BaseController {

    private final MenuApplicationService menuApplicationService;

    public MenuController(MenuApplicationService menuApplicationService) {
        this.menuApplicationService = menuApplicationService;
    }

    /**
     * 查询当前用户可见菜单
     *
     * @param session HTTP 会话
     * @return 当前用户菜单
     */
    @GetMapping("/current")
    public ResponseEntity<Result<List<MenuVO>>> listCurrentMenus(HttpSession session) {
        List<MenuVO> menus = menuApplicationService.listCurrentMenus(getCurrentUserId(session));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(Result.success(menus));
    }
}
