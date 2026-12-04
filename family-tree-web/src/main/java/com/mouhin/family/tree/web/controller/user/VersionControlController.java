package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.application.service.VersionControlApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.NodeRollbackVO;
import com.mouhin.family.tree.common.dto.OperatorContextDTO;
import com.mouhin.family.tree.common.dto.SnapshotCreateVO;
import com.mouhin.family.tree.common.dto.SnapshotPreviewVO;
import com.mouhin.family.tree.common.dto.SnapshotVO;
import com.mouhin.family.tree.common.dto.VersionDiffVO;
import com.mouhin.family.tree.common.dto.VersionHistoryPageVO;
import com.mouhin.family.tree.common.dto.VersionHistoryVO;
import com.mouhin.family.tree.common.result.Result;
import com.mouhin.family.tree.web.controller.BaseController;
import com.mouhin.family.tree.web.security.NodeAccessActionEnum;
import com.mouhin.family.tree.web.security.RequireFamilyManager;
import com.mouhin.family.tree.web.security.RequireNodeAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 版本控制控制器
 *
 * @author Family-Tree
 * @date 2026-08-28
 */
@RestController
@RequestMapping("/api/version")
public class VersionControlController extends BaseController {

    private final VersionControlApplicationService versionControlService;

    public VersionControlController(VersionControlApplicationService versionControlService) {
        this.versionControlService = versionControlService;
    }

    /**
     * 查询节点修改历史
     *
     * @param nodeId 节点ID
     * @param page   页码（从1开始）
     * @param size   每页大小
     * @param session HTTP会话
     * @return 历史记录分页视图
     */
    @GetMapping("/node/{nodeId}/history")
    @RequireNodeAccess(node = "#nodeId", action = NodeAccessActionEnum.VIEW)
    public Result<VersionHistoryPageVO<VersionHistoryVO>> getNodeHistory(@PathVariable Long nodeId,
                                                                        @RequestParam(defaultValue = "1") int page,
                                                                        @RequestParam(defaultValue = "20") int size,
                                                                        HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        return Result.success(versionControlService.getNodeHistory(nodeId, familyId, page, size));
    }

    /**
     * 查询关系修改历史
     *
     * @param relationId 关系ID
     * @param page       页码（从1开始）
     * @param size       每页大小
     * @param session    HTTP会话
     * @return 历史记录分页视图
     */
    @GetMapping("/relation/{relationId}/history")
    public Result<VersionHistoryPageVO<VersionHistoryVO>> getRelationHistory(@PathVariable Long relationId,
                                                                            @RequestParam(defaultValue = "1") int page,
                                                                            @RequestParam(defaultValue = "20") int size,
                                                                            HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        Long userId = getCurrentUserId(session);
        versionControlService.assertRelationHistoryVisible(relationId, familyId, userId);
        return Result.success(versionControlService.getRelationHistory(relationId, familyId, page, size));
    }

    /**
     * 对比节点两个版本的差异
     *
     * @param nodeId 节点ID
     * @param v1     版本号1
     * @param v2     版本号2
     * @return 字段差异列表
     */
    @GetMapping("/node/{nodeId}/compare")
    @RequireNodeAccess(node = "#nodeId", action = NodeAccessActionEnum.VIEW)
    public Result<List<VersionDiffVO>> compareNodeVersions(@PathVariable Long nodeId,
                                                           @RequestParam Integer v1,
                                                           @RequestParam Integer v2,
                                                           HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        return Result.success(versionControlService.compareNodeVersions(nodeId, v1, v2, familyId));
    }

    /**
     * 对比关系两个版本的差异
     *
     * @param relationId 关系ID
     * @param v1         版本号1
     * @param v2         版本号2
     * @return 字段差异列表
     */
    @GetMapping("/relation/{relationId}/compare")
    public Result<List<VersionDiffVO>> compareRelationVersions(@PathVariable Long relationId,
                                                               @RequestParam Integer v1,
                                                               @RequestParam Integer v2,
                                                               HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        Long userId = getCurrentUserId(session);
        versionControlService.assertRelationHistoryVisible(relationId, familyId, userId);
        return Result.success(versionControlService.compareRelationVersions(relationId, v1, v2, familyId, userId));
    }

    /**
     * 回滚节点到指定版本
     *
     * @param nodeId    节点ID
     * @param versionId 目标版本号
     * @param session   HTTP会话
     * @return 回滚后生效的节点数据与来源版本号
     */
    @PostMapping("/node/{nodeId}/rollback")
    @RequireNodeAccess(node = "#nodeId", action = NodeAccessActionEnum.OPERATE)
    public Result<NodeRollbackVO> rollbackNode(@PathVariable Long nodeId,
                                               @RequestParam Integer versionId,
                                               HttpSession session,
                                               HttpServletRequest request) {
        Long familyId = getCurrentFamilyId(session);
        String nodeData = versionControlService.rollbackNodeToVersion(nodeId, versionId, familyId,
                new OperatorContextDTO(getCurrentUserId(session),
                        (String) session.getAttribute(FamilyTreeConsts.SESSION_USERNAME),
                        getClientIp(request)));
        return Result.success(new NodeRollbackVO(nodeData, versionId));
    }

    /**
     * 创建家族快照
     *
     * @param snapshotName 快照名称
     * @param description  快照描述
     * @param session      HTTP会话
     * @param request      HTTP请求
     * @return 创建的快照ID与创建时间
     */
    @PostMapping("/snapshot")
    @RequireFamilyManager
    public Result<SnapshotCreateVO> createSnapshot(@RequestParam String snapshotName,
                                                   @RequestParam(required = false) String description,
                                                   HttpSession session,
                                                   HttpServletRequest request) {
        Long familyId = getCurrentFamilyId(session);
        Long userId = getCurrentUserId(session);
        String username = (String) session.getAttribute(FamilyTreeConsts.SESSION_USERNAME);
        return Result.success(versionControlService.createSnapshot(
                familyId,
                snapshotName,
                description != null ? description : "",
                new OperatorContextDTO(userId, username != null ? username : "", getClientIp(request))
        ));
    }

    /**
     * 列出家族的所有快照
     *
     * @param session HTTP会话
     * @return 快照条目列表
     */
    @GetMapping("/snapshot/list")
    @RequireFamilyManager
    public Result<List<SnapshotVO>> listSnapshots(HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        return Result.success(versionControlService.listSnapshots(familyId));
    }

    /**
     * 查询快照详情
     *
     * @param snapshotId 快照ID
     * @return 快照条目
     */
    @GetMapping("/snapshot/{snapshotId}")
    @RequireFamilyManager
    public Result<SnapshotVO> getSnapshot(@PathVariable Long snapshotId, HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        return Result.success(versionControlService.getSnapshot(snapshotId, familyId));
    }

    /**
     * 删除快照
     *
     * @param snapshotId 快照ID
     * @param session    HTTP会话
     * @return 操作结果
     */
    @DeleteMapping("/snapshot/{snapshotId}")
    @RequireFamilyManager
    public Result<Void> deleteSnapshot(@PathVariable Long snapshotId, HttpSession session,
                                       HttpServletRequest request) {
        Long familyId = getCurrentFamilyId(session);
        versionControlService.deleteSnapshot(snapshotId, familyId, getCurrentUserId(session),
                (String) session.getAttribute(FamilyTreeConsts.SESSION_USERNAME), getClientIp(request));
        return Result.success();
    }

    /**
     * 从快照预览恢复规模
     * <p>
     * 注意：此接口仅返回节点与关系数量供前端二次确认，实际恢复需要另行授权
     *
     * @param snapshotId 快照ID
     * @return 快照规模
     */
    @PostMapping("/snapshot/{snapshotId}/preview")
    @RequireFamilyManager
    public Result<SnapshotPreviewVO> previewSnapshotRestore(@PathVariable Long snapshotId, HttpSession session) {
        Long familyId = getCurrentFamilyId(session);
        return Result.success(versionControlService.previewSnapshot(snapshotId, familyId));
    }
}
