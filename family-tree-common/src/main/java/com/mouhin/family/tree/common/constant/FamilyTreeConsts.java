package com.mouhin.family.tree.common.constant;

/**
 * 族谱业务常量
 *
 * @author Family-Tree
 * @date 2026-07-30
 */
public final class FamilyTreeConsts {

    /**
     * 默认世代层级
     */
    public static final int DEFAULT_GENERATION = 1;
    /**
     * 最大世代层级深度
     */
    public static final int MAX_GENERATION_DEPTH = 100;
    /**
     * 节点名称最大长度
     */
    public static final int MAX_NAME_LENGTH = 50;
    /**
     * 家族名称最大长度
     */
    public static final int MAX_FAMILY_NAME_LENGTH = 100;
    /**
     * 备注最大长度
     */
    public static final int MAX_REMARK_LENGTH = 500;
    /**
     * Session 中用户ID的 key
     */
    public static final String SESSION_USER_ID = "SESSION_USER_ID";
    /**
     * Session 中用户名的 key
     */
    public static final String SESSION_USERNAME = "SESSION_USERNAME";
    /**
     * Session 中当前家族ID的 key
     */
    public static final String SESSION_FAMILY_ID = "SESSION_FAMILY_ID";
    /**
     * 邀请码长度
     */
    public static final int INVITE_CODE_LENGTH = 8;
    /**
     * 写接口限流：滑动窗口时长（秒）
     */
    public static final int RATE_LIMIT_WINDOW_SECONDS = 60;
    /**
     * 写接口限流：窗口内最大请求数
     */
    public static final int RATE_LIMIT_MAX_REQUESTS = 30;
    /**
     * 默认分页页码
     */
    public static final int DEFAULT_PAGE = 1;
    /**
     * 列表类接口的默认每页大小
     */
    public static final int DEFAULT_PAGE_SIZE = 20;
    /**
     * 分页单页条数上限（C4：拼接进 {@code LIMIT} 的 size 必须受上限常量约束）。
     *
     * <p>与 {@link #DEFAULT_PAGE_SIZE} 是两个概念，不得合并：上限是"请求最多允许多少"，
     * 默认值是"未传或越界时给多少"。上限低于 50 会让按 {@code size=50} 请求的前端
     * （通知列表与版本历史）被静默截断。</p>
     */
    public static final int MAX_PAGE_SIZE = 100;
    /**
     * 时间线接口的默认每页大小：事件按年铺陈，取 20 会截断单年记录
     */
    public static final int TIMELINE_DEFAULT_PAGE_SIZE = 50;
    /**
     * 生日 / 忌日提醒接口的默认提前天数
     */
    public static final int DEFAULT_REMINDER_DAYS = 30;
    /**
     * 批量接口的单次入参上限（标色节点列表、辈分批量保存等）
     */
    public static final int MAX_BATCH_SIZE = 100;

    /**
     * 乐观锁冲突提示
     */
    public static final String OPTIMISTIC_LOCK_CONFLICT_MESSAGE = "数据已被他人修改，请刷新后重试";
    public static final String OPTIMISTIC_LOCK_VERSION_REQUIRED_MESSAGE = "缺少数据版本号，请刷新后重试";

    private FamilyTreeConsts() {
    }
}
