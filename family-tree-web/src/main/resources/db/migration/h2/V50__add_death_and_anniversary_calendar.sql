-- 农历口径补齐批（忌日与纪念日的历法录入标记）
-- 与 mysql 侧同名脚本的语句集合必须等集，由 MigrationConventionTest 的两侧脚本等集断言拦截。
-- 背景与取舍（农历月日不建结构化列、只建"重复口径"列的理由）见 mysql 侧同名脚本头注释。
-- 语义：取 1阳历 2阴历（BirthCalendarEnum），NULL 表示未记录，读取侧按阳历口径重复。
-- 方言差异（data-and-migration-guideline.md §三）：H2 无列级 COMMENT，注释一律留在脚本头部。

ALTER TABLE family_node ADD COLUMN death_calendar INT DEFAULT NULL;
ALTER TABLE family_anniversary ADD COLUMN anniversary_calendar INT DEFAULT NULL;
