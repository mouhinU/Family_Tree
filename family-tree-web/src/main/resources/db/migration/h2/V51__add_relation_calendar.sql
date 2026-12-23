-- 婚姻设置历法录入批（结婚/离异日期按登记时的历法口径保留）
-- 与 mysql 侧同名脚本的语句集合必须等集，由 MigrationConventionTest 的两侧脚本等集断言拦截。
-- 背景与取舍（不建 lunar_marriage_date / lunar_divorce_date 而只建"重复口径"列的理由）见 mysql 侧同名脚本头注释。
-- 语义：取 1阳历 2阴历（BirthCalendarEnum），NULL 表示未记录，读取与回显按阳历口径。
-- 方言差异（data-and-migration-guideline.md §三）：H2 无列级 COMMENT，注释一律留在脚本头部。

ALTER TABLE family_relation ADD COLUMN marriage_calendar INT DEFAULT NULL;
ALTER TABLE family_relation ADD COLUMN divorce_calendar INT DEFAULT NULL;
