package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.web.controller.BaseController;
import com.mouhin.family.tree.application.service.DeathAnniversaryApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.result.Result;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 忌日提醒控制器
 *
 * @author Family-Tree
 * @date 2026-08-04
 */
@RestController
@RequestMapping("/api/death-anniversary")
public class DeathAnniversaryController extends BaseController {

    private final DeathAnniversaryApplicationService deathAnniversaryService;

    public DeathAnniversaryController(DeathAnniversaryApplicationService deathAnniversaryService) {
        this.deathAnniversaryService = deathAnniversaryService;
    }

    /**
     * 获取未来 N 天内的忌日提醒列表
     *
     * @param days 提前天数（默认 {@value FamilyTreeConsts#DEFAULT_REMINDER_DAYS} 天）
     */
    @GetMapping
    public Result<List<DeathAnniversaryApplicationService.DeathAnniversaryDTO>> upcoming(
            @RequestParam(defaultValue = "" + FamilyTreeConsts.DEFAULT_REMINDER_DAYS) int days,
            HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        Long userId = getCurrentUserId(session);
        return Result.success(deathAnniversaryService.getUpcoming(familyId, userId, days));
    }
}
