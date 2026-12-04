package com.mouhin.family.tree.web.controller.admin;

import com.mouhin.family.tree.application.service.PlatformAdminApplicationService;
import com.mouhin.family.tree.common.dto.OperationLogQuery;
import com.mouhin.family.tree.common.dto.PageResult;
import com.mouhin.family.tree.common.dto.PlatformOperationLogVO;
import com.mouhin.family.tree.common.result.Result;
import com.mouhin.family.tree.web.controller.BaseController;
import com.mouhin.family.tree.web.security.RequireSystemAdmin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台（系统）管理员操作日志控制器：跨家族的日志检索。
 *
 * <p>检索是只读能力，不改动任何留痕；家族维度可选，不传即查全平台。
 * 日期区间按整天语义解释，起止时刻的换算由应用层完成。</p>
 *
 * @author Family-Tree
 * @date 2026-11-16
 */
@RestController
@RequestMapping("/api/admin")
public class AdminLogController extends BaseController {

    private final PlatformAdminApplicationService platformAdminService;

    public AdminLogController(PlatformAdminApplicationService platformAdminService) {
        this.platformAdminService = platformAdminService;
    }

    /**
     * 分页检索平台操作日志
     *
     * @param query 检索条件对象，由同名查询参数绑定（familyId / operationType / keyword /
     *              startDate / endDate / page / size）
     * @return 日志分页结果
     */
    @GetMapping("/logs")
    @RequireSystemAdmin
    public Result<PageResult<PlatformOperationLogVO>> listLogs(OperationLogQuery query) {
        query.setKeyword(normalizeSearchKeyword(query.getKeyword()));
        return Result.success(platformAdminService.listOperationLogs(query));
    }

    /**
     * 列出日志中实际出现过的操作类型，供检索表单填充下拉候选
     *
     * @return 去重并字典序排列的操作类型编码
     */
    @GetMapping("/log-types")
    @RequireSystemAdmin
    public Result<List<String>> listOperationTypes() {
        return Result.success(platformAdminService.listOperationTypes());
    }
}
