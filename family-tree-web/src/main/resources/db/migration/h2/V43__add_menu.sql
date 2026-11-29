-- 菜单与角色菜单关系（H2）
-- V43__add_menu.sql
--
-- 与 mysql 同名迁移等义，差异同 V42：H2 不支持列级 COMMENT 与内联 KEY，
-- 索引改为独立 CREATE INDEX 语句，DATETIME 用 TIMESTAMP，无 ON UPDATE。
-- 种子 INSERT 两轨逐字相同；角色绑定真源与菜单边界说明见 mysql 版注释。

CREATE TABLE IF NOT EXISTS menu (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    menu_key            VARCHAR(64)  NOT NULL,
    title               VARCHAR(50)  NOT NULL,
    icon                VARCHAR(50)  DEFAULT NULL,
    group_key           VARCHAR(20)  NOT NULL,
    required_capability VARCHAR(32)  NOT NULL,
    is_enabled          TINYINT      NOT NULL DEFAULT 1,
    is_locked           TINYINT      NOT NULL DEFAULT 0,
    disable_reason      VARCHAR(200) DEFAULT NULL,
    family_overridable  TINYINT      NOT NULL DEFAULT 1,
    order_no            INT          NOT NULL,
    create_time         TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    update_time         TIMESTAMP    DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_menu_key ON menu(menu_key);
CREATE INDEX IF NOT EXISTS idx_menu_render ON menu(is_enabled, order_no);

CREATE TABLE IF NOT EXISTS role_menu (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_key    VARCHAR(32) NOT NULL,
    menu_key    VARCHAR(64) NOT NULL,
    create_time TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP    DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_role_menu ON role_menu(role_key, menu_key);
CREATE INDEX IF NOT EXISTS idx_role_menu_menu ON role_menu(menu_key);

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
