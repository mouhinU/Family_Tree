-- 农历口径补齐批（忌日与纪念日的历法录入标记）
-- 背景：出生侧自 V12 起有 lunar_birth_date、V38 起有 birth_calendar，提醒与详情都能按阴历口径处理；
--   忌日与纪念日只有农历展示串（或干脆没有），无法回答"这条记录当初是按哪个历法登记的"，
--   于是农历生日/忌日只能按阳历同月同日重复——实测 1986 年八月十五对应 09-18、1987 年同期对应 10-07，
--   逐年错位最多 19 天。本批只加"重复口径"这一列，不加 lunar_month/lunar_day/lunar_leap 结构化列：
--   农历月日恒可由阳历真值经 cn.6tail:lunar 换算表推出（与前端 lunar-javascript 同版本同表），
--   再加列即多写一份可漂移的副本，须额外配护栏，收益不抵成本。
-- 语义：death_calendar / anniversary_calendar 取 1阳历 2阴历（见 BirthCalendarEnum），NULL 表示未记录，
--   读取侧按阳历口径重复，与 birth_calendar 的过渡口径完全一致；历史行不需回填即自洽。
-- 不加索引：两列只有 1/2/NULL 三个取值，且现网 family_node 246 行、family_anniversary ≤78 行，
--   选择性过低，加索引反致优化器误选（与 V49 同一判据）。
-- 纯追加列、无写入语义变更，故不需停机窗口（区别于 V49 的写锁改造）。
-- 两侧同批：与本文件同名同表集合的 h2 脚本由 MigrationConventionTest 的等集断言拦截。

ALTER TABLE `family_node` ADD COLUMN `death_calendar` INT DEFAULT NULL COMMENT '去世日期录入历法：1阳历 2阴历，NULL未记录';
ALTER TABLE `family_anniversary` ADD COLUMN `anniversary_calendar` INT DEFAULT NULL COMMENT '纪念日录入历法：1阳历 2阴历，NULL按阳历重复';
