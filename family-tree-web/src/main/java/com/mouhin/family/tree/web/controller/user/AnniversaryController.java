package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.web.controller.BaseController;
import com.mouhin.family.tree.application.service.AnniversaryApplicationService;
import com.mouhin.family.tree.application.service.FamilyNodeVisibilityApplicationService;
import com.mouhin.family.tree.common.dto.AnniversaryDTO;
import com.mouhin.family.tree.common.dto.CreatedIdVO;
import com.mouhin.family.tree.common.dto.AnniversaryVO;
import com.mouhin.family.tree.common.result.Result;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 家族纪念日控制器
 *
 * @author Family-Tree
 * @date 2026-08-30
 */
@RestController
@RequestMapping("/api/anniversary")
public class AnniversaryController extends BaseController {

    private final AnniversaryApplicationService anniversaryApplicationService;
    private final FamilyNodeVisibilityApplicationService visibilityService;

    public AnniversaryController(AnniversaryApplicationService anniversaryApplicationService,
                                 FamilyNodeVisibilityApplicationService visibilityService) {
        this.anniversaryApplicationService = anniversaryApplicationService;
        this.visibilityService = visibilityService;
    }

    /**
     * 查询家族纪念日列表（含距下次纪念日天数）
     */
    @GetMapping
    public Result<List<AnniversaryVO>> listAnniversaries(HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        Long userId = getCurrentUserId(session);
        return Result.success(anniversaryApplicationService.listAnniversaries(familyId, userId));
    }

    /**
     * 新增纪念日
     */
    @PostMapping
    public Result<CreatedIdVO> createAnniversary(@Valid @RequestBody AnniversaryDTO dto,
                                                         HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        Long userId = getCurrentUserId(session);
        if (dto.getNodeId() != null) {
            visibilityService.assertOperableNode(familyId, userId, dto.getNodeId());
        }
        Long id = anniversaryApplicationService.createAnniversary(familyId, userId, dto);
        return Result.success(new CreatedIdVO(id));
    }

    /**
     * 更新纪念日（仅创建者）
     */
    @PutMapping("/{id}")
    public Result<Void> updateAnniversary(@PathVariable Long id,
                                          @Valid @RequestBody AnniversaryDTO dto,
                                          HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        Long userId = getCurrentUserId(session);
        if (dto.getNodeId() != null) {
            visibilityService.assertOperableNode(familyId, userId, dto.getNodeId());
        }
        anniversaryApplicationService.updateAnniversary(familyId, id, userId, dto);
        return Result.success();
    }

    /**
     * 删除纪念日（仅创建者）
     */
    @DeleteMapping("/{id}")
    public Result<Void> deleteAnniversary(@PathVariable Long id, HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        anniversaryApplicationService.deleteAnniversary(familyId, id, getCurrentUserId(session));
        return Result.success();
    }
}
