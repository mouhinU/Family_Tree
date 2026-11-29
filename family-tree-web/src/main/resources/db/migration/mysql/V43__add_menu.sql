-- 菜单与角色菜单关系（MySQL）
-- V43__add_menu.sql
--
-- 角色绑定真源不落 user_role：家族轴取 family_member.role，平台轴取 platformAdminUsernames，
-- 未入族用户派生为 FAMILY_GUEST。role_menu 只收窄菜单可见性，不替代服务端能力断言。
-- 退出、搜索、通知、AI 浮标、画布工具栏与节点右键菜单不属于导航菜单，不入本表。

CREATE TABLE IF NOT EXISTS menu (
    id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    menu_key            VARCHAR(64)     NOT NULL COMMENT '菜单稳定标识，前端事件委托使用',
    title               VARCHAR(50)     NOT NULL COMMENT '菜单显示名称',
    icon                VARCHAR(50)     DEFAULT NULL COMMENT '可选图标标识',
    group_key           VARCHAR(20)     NOT NULL COMMENT '管理页分组键',
    required_capability VARCHAR(32)     NOT NULL COMMENT '代码能力说明，服务端以代码目录为鉴权上限',
    is_enabled          TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '是否启用',
    is_locked           TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '锁定项不可从角色授权中移除',
    disable_reason      VARCHAR(200)    DEFAULT NULL COMMENT '禁用原因',
    family_overridable  TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '是否允许未来家族级覆盖',
    order_no            INT             NOT NULL COMMENT '全局渲染顺序，同时作为顶栏保留优先级',
    create_time         DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time         DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_menu_key (menu_key),
    KEY idx_menu_render (is_enabled, order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='应用导航菜单表';

CREATE TABLE IF NOT EXISTS role_menu (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    role_key    VARCHAR(32)     NOT NULL COMMENT '角色标识，对应 role.role_key',
    menu_key    VARCHAR(64)     NOT NULL COMMENT '菜单标识，对应 menu.menu_key',
    create_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_menu (role_key, menu_key),
    KEY idx_role_menu_menu (menu_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色菜单授权表';

INSERT INTO menu (menu_key, title, icon, group_key, required_capability,
                  is_enabled, is_locked, disable_reason, family_overridable, order_no) VALUES
    ('TIMELINE',          '时间线',       'timeline',  'TREE',     'FAMILY_READ',    1, 0, NULL, 1, 10),
    ('RELATION_PATH',     '关系路径',     'relation',  'TREE',     'FAMILY_READ',    1, 0, NULL, 1, 20),
    ('MESSAGE',           '留言板',       'message',   'CONTENT',  'FAMILY_READ',    1, 0, NULL, 1, 30),
    ('PROFILE',           '个人信息',     'profile',   'ENTRY',    'ACCOUNT',        1, 1, NULL, 1, 40),
    ('FAMILY_SWITCH',     '切换家族',     'switch',    'ENTRY',    'ACCOUNT',        1, 1, NULL, 1, 50),
    ('GENERATION',        '辈分管理',     'generation','FAMILY',   'FAMILY_READ',    1, 0, NULL, 1, 60),
    ('FAMILY',            '家族管理',     'family',    'FAMILY',   'FAMILY_READ',    1, 0, NULL, 1, 70),
    ('HOME',              '首页',         'home',      'ENTRY',    'ACCOUNT',        1, 1, NULL, 1, 80),
    ('FAMILY_PORTAL',     '我的家族',     'portal',    'ENTRY',    'ACCOUNT',        1, 0, NULL, 1, 90),
    ('INVITE',            '邀请族人',     'invite',    'FAMILY',   'FAMILY_READ',    1, 0, NULL, 1, 100),
    ('DEATH_ANNIVERSARY', '忌日提醒',     'calendar',  'REMINDER', 'FAMILY_READ',    1, 0, NULL, 1, 110),
    ('BIRTHDAY',          '生日提醒',     'birthday',  'REMINDER', 'FAMILY_READ',    1, 0, NULL, 1, 120),
    ('ANNIVERSARY',       '纪念日管理',   'heart',     'REMINDER', 'FAMILY_READ',    1, 0, NULL, 1, 130),
    ('ALBUM',             '家族相册',     'album',     'CONTENT',  'FAMILY_READ',    1, 0, NULL, 1, 140),
    ('FORUM',             '家族论坛',     'forum',     'CONTENT',  'FAMILY_READ',    1, 0, NULL, 1, 150),
    ('CHAT',              '私信',         'chat',      'CONTENT',  'FAMILY_READ',    1, 0, NULL, 1, 160),
    ('EVENT',             '活动组织',     'event',     'CONTENT',  'FAMILY_READ',    1, 0, NULL, 1, 170),
    ('EXPORT_PDF',        '导出族谱',     'export',    'DATA_IO',  'FAMILY_READ',    1, 0, NULL, 1, 180),
    ('GEDCOM_EXPORT',     '导出GEDCOM',   'export',    'DATA_IO',  'FAMILY_MANAGER', 1, 0, NULL, 0, 190),
    ('GEDCOM_IMPORT',     '导入GEDCOM',   'import',    'DATA_IO',  'FAMILY_MANAGER', 1, 0, NULL, 0, 200),
    ('OPERATION_LOG',     '操作日志',     'log',       'GOVERN',   'FAMILY_MANAGER', 1, 0, NULL, 0, 210),
    ('ADD_ROOT',          '添加始祖',     'add',       'GOVERN',   'FAMILY_MANAGER', 1, 0, NULL, 0, 220),
    ('ADMIN',             '平台管理',     'admin',     'GOVERN',   'PLATFORM_ADMIN', 1, 0, NULL, 0, 230);

INSERT INTO role_menu (role_key, menu_key)
SELECT 'FAMILY_OWNER', menu_key FROM menu
WHERE required_capability <> 'PLATFORM_ADMIN';

INSERT INTO role_menu (role_key, menu_key)
SELECT 'FAMILY_ADMIN', menu_key FROM menu
WHERE required_capability <> 'PLATFORM_ADMIN';

INSERT INTO role_menu (role_key, menu_key)
SELECT 'FAMILY_MEMBER', menu_key
FROM menu
WHERE required_capability IN ('ACCOUNT', 'FAMILY_READ');

INSERT INTO role_menu (role_key, menu_key)
SELECT 'PLATFORM_ADMIN', menu_key
FROM menu
WHERE menu_key = 'ADMIN';

INSERT INTO role_menu (role_key, menu_key)
SELECT 'FAMILY_GUEST', menu_key
FROM menu
WHERE menu_key IN ('HOME', 'PROFILE', 'FAMILY_SWITCH');
