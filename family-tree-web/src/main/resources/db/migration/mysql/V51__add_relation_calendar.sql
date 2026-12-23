-- 婚姻设置历法录入批（结婚/离异日期按登记时的历法口径保留）
-- 背景：出生侧自 V38 有 birth_calendar、忌日与纪念日自 V50 有 death_calendar / anniversary_calendar，
--   婚姻两个日期（V1 建表即有的 marriage_date 与 divorce_date）只有阳历真值，无"当初按哪个历法登记"的记号，
--   于是按阴历记结婚日期的夫妻在页面上只能看到阳历日，与忌日批同一缺口。本批把该记号补到关系表上。
-- 只加"重复口径"列、不加 lunar_marriage_date / lunar_divorce_date：
--   农历串恒可由阳历真值经 cn.6tail:lunar 换算表推出（后端 LunarSolarUtil.solarToLunar 权威推导，
--   时间线 MARRIAGE 事件的 lunarDate 已在读时派生），再落一列即多写一份可漂移的副本并须配巡检护栏。
--   与 family_node 保留 lunar_birth_date 的差别在于该表存在"只有农历、无阳历"的历史行，
--   family_relation 无该形态数据（该表此前既无历法列也无农历列，农历串从未落库），故派生即够、不需存。
-- 语义：marriage_calendar / divorce_calendar 取 1阳历 2阴历（见 BirthCalendarEnum），NULL 表示未记录，
--   读取与回显按阳历口径，与 birth_calendar / death_calendar 的过渡口径完全一致；历史行不需回填即自洽。
-- 不加索引：两列只有 1/2/NULL 三个取值，且现网 family_relation 属百行级（2026-12-09 只读枚举 236 行），
--   选择性过低（与 V49/V50 同一判据）。
-- 纯追加列、无写入语义变更，故不需停机窗口（区别于 V49 的写锁改造）。
-- 两侧同批：与本文件同名同表集合的 h2 脚本由 MigrationConventionTest 的等集断言拦截。

ALTER TABLE `family_relation` ADD COLUMN `marriage_calendar` INT DEFAULT NULL COMMENT '结婚日期录入历法：1阳历 2阴历，NULL未记录';
ALTER TABLE `family_relation` ADD COLUMN `divorce_calendar` INT DEFAULT NULL COMMENT '离异日期录入历法：1阳历 2阴历，NULL未记录';
