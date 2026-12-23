package com.mouhin.family.tree.web.integration;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 迁移脚本约定回归（AGENTS.md C1「新建表必备六字段」与 §三「双方言成对提交」）。
 * <p>
 * 这两条约定此前只有分册文字与评审兜底，本仓库未配置任何静态检查（AGENTS.md G2）。本类把它们转为
 * {@code ./mvnw verify} 硬拦截：
 * <ul>
 *   <li>h2 与 mysql 两侧脚本名逐一对应、版本号不重复；</li>
 *   <li>版本号 <b>大于</b> {@value #SIX_FIELD_BASELINE_VERSION} 的每个 {@code CREATE TABLE} 必须声明六个审计列；</li>
 *   <li>V48 存量审计列对齐批在 h2 与 mysql 两侧覆盖同一张表集合（{@link #legacyAuditColumnAlignmentCoversBothDialectsEqually()}）；</li>
 *   <li>V50 农历口径批的两条录入历法列在两侧补到同一张表且不含其他列（{@link #calendarColumnAdditionsAlignAcrossBothDialects()}）；</li>
 *   <li>V51 婚姻设置历法批的两条录入历法列只补到 {@code family_relation} 且不含农历文本列
 *       （{@link #relationCalendarColumnsAlignAcrossBothDialects()}）。</li>
 * </ul>
 * V47 及以前的建表脚本属 ADR-006 冻结的存量表，不在该断言射程内；其 {@code create_time} / {@code update_time}
 * 已由 V48 更名为 {@code gmt_create} / {@code gmt_modified}（见 {@link #legacyAuditColumnAlignmentCoversBothDialectsEqually()}）。
 * {@link #auditColumnDetectorFlagsBaselineEraScript()} 以真实的 V43 脚本反证检测器自身有效，
 * 不让「下一个新表」成为该逻辑的第一次也是唯一一次执行。
 *
 * @author Family-Tree
 * @date 2026-12-05
 */
class MigrationConventionTest {

    /** 六字段基线生效边界：V47（含）之前为存量冻结，之后的新建表必须齐备六字段。 */
    private static final int SIX_FIELD_BASELINE_VERSION = 47;

    /** 基线取证（2026-12-05 登记，2026-12-09 随 V48 复跑）：双方言各 48 支脚本、各 34 条建表语句，作下界防空转。 */
    private static final int MIN_CREATE_TABLE_BLOCKS_PER_DIALECT = 34;

    /** 六个必备审计列（AGENTS.md C1）。 */
    private static final List<String> REQUIRED_AUDIT_COLUMNS =
            List.of("id", "gmt_create", "gmt_modified", "creator", "modifier", "is_deleted");

    /** 存量审计列对齐批的版本号（台账 G16，2026-12-09）。 */
    private static final int LEGACY_ALIGNMENT_VERSION = 48;

    /** 存量业务表数（34 张 @TableName 表，不含 {@code flyway_schema_history}）。 */
    private static final int LEGACY_TABLE_COUNT = 34;

    /** 其中 V48 之前已有 {@code update_time}、走更名而非补列的表数。 */
    private static final int LEGACY_UPDATE_RENAME_COUNT = 23;

    /** 其中纯追加写入、由 V48 补 {@code gmt_modified} 的表数（= 上两者之差）。 */
    private static final int LEGACY_MODIFIED_ADDED_COUNT = LEGACY_TABLE_COUNT - LEGACY_UPDATE_RENAME_COUNT;

    /** 农历口径批（V50，2026-12-22）的版本号与该批新增的录入历法列。 */
    private static final int CALENDAR_COLUMN_VERSION = 50;
    private static final String DEATH_CALENDAR_COLUMN = "death_calendar";
    private static final String ANNIVERSARY_CALENDAR_COLUMN = "anniversary_calendar";

    /** 婚姻设置历法批（V51，2026-12-23）的版本号与该批新增的两条录入历法列。 */
    private static final int RELATION_CALENDAR_VERSION = 51;
    private static final String MARRIAGE_CALENDAR_COLUMN = "marriage_calendar";
    private static final String DIVORCE_CALENDAR_COLUMN = "divorce_calendar";

    /** V43（{@code menu} / {@code role_menu}）为基线期最后一次建表，只含 {@code id} 一个必备列。 */
    private static final int BASELINE_ERA_VERSION = 43;
    private static final int BASELINE_ERA_TABLE_COUNT = 2;
    private static final List<String> BASELINE_ERA_MISSING_COLUMNS =
            List.of("gmt_create", "gmt_modified", "creator", "modifier", "is_deleted");

    private static final String DIALECT_H2 = "h2";
    private static final String DIALECT_MYSQL = "mysql";

    /** 迁移文件名口径：{@code V{n}__{描述}.sql}。 */
    private static final Pattern VERSION_PATTERN = Pattern.compile("^V(\\d+)__[^/\\\\]+\\.sql$");

    /** 建表起始行：{@code CREATE TABLE [IF NOT EXISTS] 名称 (}，括号后余文计入列定义。 */
    private static final Pattern CREATE_TABLE_START = Pattern.compile(
            "(?i)^\\s*create\\s+table\\s+(?:if\\s+not\\s+exists\\s+)?[`\"]?(?<name>[a-z0-9_]+)[`\"]?\\s*\\((?<tail>.*)$");

    /** 表名与列名两侧的反引号 / 双引号可选。 */
    private static final String OPT_QUOTE = "[`\"]?";

    /** {@code ALTER TABLE t RENAME COLUMN a TO b}，分组 1 表名、2 原列名、3 新列名。 */
    private static final Pattern RENAME_COLUMN = Pattern.compile(
            "(?i)^\\s*alter\\s+table\\s+" + OPT_QUOTE + "([a-z0-9_]+)" + OPT_QUOTE
                    + "\\s+rename\\s+column\\s+" + OPT_QUOTE + "(\\w+)" + OPT_QUOTE
                    + "\\s+to\\s+" + OPT_QUOTE + "(\\w+)");

    /** {@code ALTER TABLE t ADD COLUMN c ...}，分组 1 表名、2 新列名。 */
    private static final Pattern ADD_COLUMN = Pattern.compile(
            "(?i)^\\s*alter\\s+table\\s+" + OPT_QUOTE + "([a-z0-9_]+)" + OPT_QUOTE
                    + "\\s+add\\s+column\\s+" + OPT_QUOTE + "(\\w+)");

    /** 列定义行首的标识符（反引号可选）。 */
    private static final Pattern LEADING_IDENTIFIER = Pattern.compile("^\\s*[`\"]?([a-z0-9_]+)");

    private final PathMatchingResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();

    @Test
    void bothDialectsCarryIdenticalMigrationScripts() throws IOException {
        Set<String> h2Scripts = scriptNames(DIALECT_H2);
        Set<String> mysqlScripts = scriptNames(DIALECT_MYSQL);

        assertTrue(h2Scripts.size() >= SIX_FIELD_BASELINE_VERSION && mysqlScripts.size() >= SIX_FIELD_BASELINE_VERSION,
                "两侧脚本数低于 V47 基线，说明 classpath 资源定位失效");
        assertEquals(difference(h2Scripts, mysqlScripts), Set.of(),
                "仅存在于 h2 侧的迁移脚本（mysql 侧缺同版本会在校验或运行期缺表）");
        assertEquals(difference(mysqlScripts, h2Scripts), Set.of(),
                "仅存在于 mysql 侧的迁移脚本（h2 侧缺同版本会让本地与 CI 的库结构落后）");
        assertNoDuplicateVersion(h2Scripts);
        assertNoDuplicateVersion(mysqlScripts);

        assertEquals(createTables(DIALECT_H2).size(), createTables(DIALECT_MYSQL).size(),
                "双方言建表语句数量必须一致");
        assertTrue(createTables(DIALECT_MYSQL).size() >= MIN_CREATE_TABLE_BLOCKS_PER_DIALECT,
                "扫描到的建表语句少于取证值，说明解析或资源定位失效，本类断言将退化为空转");
    }

    @Test
    void tablesCreatedAfterBaselineDeclareAllSixAuditColumns() throws IOException {
        for (String dialect : List.of(DIALECT_H2, DIALECT_MYSQL)) {
            for (CreateTable table : createTables(dialect)) {
                if (table.version() <= SIX_FIELD_BASELINE_VERSION) {
                    continue;
                }
                assertEquals(List.of(), missingAuditColumns(table),
                        dialect + " 侧 V" + table.version() + " 的表 " + table.name() + " 缺 C1 必备审计列");
            }
        }
    }

    @Test
    void auditColumnDetectorFlagsBaselineEraScript() throws IOException {
        List<CreateTable> legacyTables = new ArrayList<>();
        for (CreateTable table : createTables(DIALECT_MYSQL)) {
            if (table.version() == BASELINE_ERA_VERSION) {
                legacyTables.add(table);
            }
        }

        assertEquals(BASELINE_ERA_TABLE_COUNT, legacyTables.size(), "V43 建 menu 与 role_menu 两张表，解析须全部命中");
        for (CreateTable table : legacyTables) {
            assertEquals(BASELINE_ERA_MISSING_COLUMNS, missingAuditColumns(table),
                    "基线期脚本恰缺 5 列：口径变化须先改本断言，不得静默放宽检测");
        }
    }

    /**
     * V48 存量对齐批护栏：时间列更名与 {@code creator} / {@code modifier} 补列在两侧覆盖<b>同一张表集合</b>，
     * 且本批刻意<b>不含</b> {@code is_deleted}（只加列而 DO 无 {@code deleted} 字段属 C1 禁止的半套形态，
     * 启用须按表走 {@code LegacyLogicDeleteGuardTest} 白名单与点名授权）。
     * <p>
     * 断言按集合等值而非计数，故"只改了一侧""漏了一张表""把 is_deleted 顺手加进来"三种漂移都会当场转红。
     */
    @Test
    void legacyAuditColumnAlignmentCoversBothDialectsEqually() throws IOException {
        Set<String> createRenamed = tablesRenamed(DIALECT_MYSQL, LEGACY_ALIGNMENT_VERSION, "create_time");
        assertEquals(LEGACY_TABLE_COUNT, createRenamed.size(),
                "mysql 侧 create_time 更名表数须等于存量表取证数，低于即说明有表被漏掉或脚本被改写");
        assertEquals(createRenamed, tablesRenamed(DIALECT_H2, LEGACY_ALIGNMENT_VERSION, "create_time"),
                "两侧 create_time 更名覆盖的表集合必须等集");

        Set<String> updateRenamed = tablesRenamed(DIALECT_MYSQL, LEGACY_ALIGNMENT_VERSION, "update_time");
        assertEquals(LEGACY_UPDATE_RENAME_COUNT, updateRenamed.size(), "已有 update_time 的存量表数为取证值");
        assertEquals(updateRenamed, tablesRenamed(DIALECT_H2, LEGACY_ALIGNMENT_VERSION, "update_time"),
                "两侧 update_time 更名覆盖的表集合必须等集");
        assertEquals(LEGACY_MODIFIED_ADDED_COUNT, difference(createRenamed, updateRenamed).size(),
                "更名 update_time 之外的存量表应由 V48 补 gmt_modified，两侧差集须等于纯追加表数");

        for (String column : List.of("gmt_modified", "creator", "modifier")) {
            Set<String> mysqlTables = tablesAdded(DIALECT_MYSQL, LEGACY_ALIGNMENT_VERSION, column);
            assertEquals(mysqlTables, tablesAdded(DIALECT_H2, LEGACY_ALIGNMENT_VERSION, column),
                    column + " 的补列覆盖集合在两侧必须等集");
            int expected = "gmt_modified".equals(column)
                    ? LEGACY_MODIFIED_ADDED_COUNT : LEGACY_TABLE_COUNT;
            assertEquals(expected, mysqlTables.size(), column + " 补列覆盖的表数不符");
        }

        for (String dialect : List.of(DIALECT_H2, DIALECT_MYSQL)) {
            assertTrue(tablesAdded(dialect, LEGACY_ALIGNMENT_VERSION, "is_deleted").isEmpty(),
                    dialect + " 侧不得由 V48 引入 is_deleted：启用逻辑删除属按表决策");
        }
    }

    /**
     * V50 农历口径批护栏：两条「重复口径」列各补到一张表、两侧表集合等值，且该批<b>只</b>补这两列。
     * <p>
     * 本批刻意不建 {@code lunar_month} / {@code lunar_day} / {@code lunar_leap} 结构化列（农历月日恒可由阳历
     * 真值经换算表推出，加列即多写一份可漂移副本），故多出的列同样会被本断言拦下。
     */
    @Test
    void calendarColumnAdditionsAlignAcrossBothDialects() throws IOException {
        for (String dialect : List.of(DIALECT_H2, DIALECT_MYSQL)) {
            assertEquals(Set.of(DEATH_CALENDAR_COLUMN, ANNIVERSARY_CALENDAR_COLUMN),
                    columnsAdded(dialect, CALENDAR_COLUMN_VERSION),
                    dialect + " 侧 V" + CALENDAR_COLUMN_VERSION + " 只应补这两条录入历法列");
        }

        assertEquals(Set.of("family_node"),
                tablesAdded(DIALECT_MYSQL, CALENDAR_COLUMN_VERSION, DEATH_CALENDAR_COLUMN),
                "death_calendar 应且只应补到 family_node");
        assertEquals(Set.of("family_anniversary"),
                tablesAdded(DIALECT_MYSQL, CALENDAR_COLUMN_VERSION, ANNIVERSARY_CALENDAR_COLUMN),
                "anniversary_calendar 应且只应补到 family_anniversary");
        for (String column : List.of(DEATH_CALENDAR_COLUMN, ANNIVERSARY_CALENDAR_COLUMN)) {
            assertEquals(tablesAdded(DIALECT_MYSQL, CALENDAR_COLUMN_VERSION, column),
                    tablesAdded(DIALECT_H2, CALENDAR_COLUMN_VERSION, column),
                    column + " 的补列表集合在两侧必须等集");
        }
    }

    /**
     * V51 婚姻设置历法批护栏：两条「录入历法」列只补到 {@code family_relation}、两侧集合等值，且该批
     * <b>只</b>补这两列。本批刻意不建 {@code lunar_marriage_date} / {@code lunar_divorce_date}——农历串恒可由
     * 阳历真值派生（时间线 MARRIAGE 事件的 {@code lunarDate} 已在读时推导），多出的列同样会被本断言拦下。
     */
    @Test
    void relationCalendarColumnsAlignAcrossBothDialects() throws IOException {
        for (String dialect : List.of(DIALECT_H2, DIALECT_MYSQL)) {
            assertEquals(Set.of(MARRIAGE_CALENDAR_COLUMN, DIVORCE_CALENDAR_COLUMN),
                    columnsAdded(dialect, RELATION_CALENDAR_VERSION),
                    dialect + " 侧 V" + RELATION_CALENDAR_VERSION + " 只应补这两条录入历法列");
        }

        for (String column : List.of(MARRIAGE_CALENDAR_COLUMN, DIVORCE_CALENDAR_COLUMN)) {
            assertEquals(Set.of("family_relation"),
                    tablesAdded(DIALECT_MYSQL, RELATION_CALENDAR_VERSION, column),
                    column + " 应且只应补到 family_relation");
            assertEquals(tablesAdded(DIALECT_MYSQL, RELATION_CALENDAR_VERSION, column),
                    tablesAdded(DIALECT_H2, RELATION_CALENDAR_VERSION, column),
                    column + " 的补列表集合在两侧必须等集");
        }
    }

    private Set<String> difference(Set<String> left, Set<String> right) {
        Set<String> only = new LinkedHashSet<>(left);
        only.removeAll(right);
        return only;
    }

    private void assertNoDuplicateVersion(Set<String> scriptNames) {
        List<Integer> versions = scriptNames.stream().map(this::extractVersion).sorted().toList();
        Set<Integer> distinct = new LinkedHashSet<>(versions);
        assertEquals(distinct.size(), versions.size(), "迁移版本号不得重复：" + versions);
    }

    private Set<String> tablesRenamed(String dialect, int version, String fromColumn) throws IOException {
        Set<String> tables = new LinkedHashSet<>();
        for (String line : scriptLines(dialect, version)) {
            Matcher matcher = RENAME_COLUMN.matcher(line);
            if (matcher.find() && matcher.group(2).equalsIgnoreCase(fromColumn)) {
                tables.add(matcher.group(1).toLowerCase(Locale.ROOT));
            }
        }
        return tables;
    }

    private Set<String> tablesAdded(String dialect, int version, String column) throws IOException {
        Set<String> tables = new LinkedHashSet<>();
        for (String line : scriptLines(dialect, version)) {
            Matcher matcher = ADD_COLUMN.matcher(line);
            if (matcher.find() && matcher.group(2).equalsIgnoreCase(column)) {
                tables.add(matcher.group(1).toLowerCase(Locale.ROOT));
            }
        }
        return tables;
    }

    /** 指定版本脚本内所有 {@code ADD COLUMN} 的新列名（小写），用于断言该批未顺手加别的列。 */
    private Set<String> columnsAdded(String dialect, int version) throws IOException {
        Set<String> columns = new LinkedHashSet<>();
        for (String line : scriptLines(dialect, version)) {
            Matcher matcher = ADD_COLUMN.matcher(line);
            if (matcher.find()) {
                columns.add(matcher.group(2).toLowerCase(Locale.ROOT));
            }
        }
        return columns;
    }

    private List<String> scriptLines(String dialect, int version) throws IOException {
        for (Resource resource : resources(dialect)) {
            if (extractVersion(resource.getFilename()) == version) {
                return read(resource).lines().toList();
            }
        }
        throw new IllegalStateException("缺少 V" + version + " 迁移脚本：" + dialect);
    }

    private List<CreateTable> createTables(String dialect) throws IOException {
        List<CreateTable> tables = new ArrayList<>();
        for (Resource resource : resources(dialect)) {
            tables.addAll(parseCreateTables(read(resource), extractVersion(resource.getFilename())));
        }
        return tables;
    }

    private List<CreateTable> parseCreateTables(String script, int version) {
        List<CreateTable> tables = new ArrayList<>();
        List<String> lines = script.lines().toList();
        int index = 0;
        while (index < lines.size()) {
            Matcher start = CREATE_TABLE_START.matcher(lines.get(index));
            if (!start.matches()) {
                index++;
                continue;
            }
            StringBuilder body = new StringBuilder(start.group("tail"));
            index++;
            while (index < lines.size() && !isBlockEnd(lines.get(index))) {
                body.append(System.lineSeparator()).append(lines.get(index));
                index++;
            }
            tables.add(new CreateTable(version, start.group("name"), body.toString()));
            index++;
        }
        return tables;
    }

    private boolean isBlockEnd(String line) {
        return line.stripLeading().startsWith(")");
    }

    private List<String> missingAuditColumns(CreateTable table) {
        Set<String> declared = new LinkedHashSet<>();
        for (String line : table.ddl().lines().toList()) {
            Matcher identifier = LEADING_IDENTIFIER.matcher(line);
            if (identifier.find()) {
                declared.add(identifier.group(1).toLowerCase(Locale.ROOT));
            }
        }
        return REQUIRED_AUDIT_COLUMNS.stream().filter(column -> !declared.contains(column)).toList();
    }

    private Set<String> scriptNames(String dialect) throws IOException {
        Set<String> names = new LinkedHashSet<>();
        for (Resource resource : resources(dialect)) {
            names.add(resource.getFilename());
        }
        return names;
    }

    private Resource[] resources(String dialect) throws IOException {
        return resourceResolver.getResources("classpath:db/migration/" + dialect + "/*.sql");
    }

    private String read(Resource resource) {
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("无法读取迁移脚本：" + resource.getDescription(), e);
        }
    }

    private int extractVersion(String fileName) {
        Matcher matcher = VERSION_PATTERN.matcher(fileName);
        if (!matcher.matches()) {
            throw new IllegalStateException("迁移文件名不符合 V{n}__desc.sql 口径：" + fileName);
        }
        return Integer.parseInt(matcher.group(1));
    }

    /**
     * 单条建表语句的解析结果。
     *
     * @param version 迁移版本号
     * @param name    表名
     * @param ddl     最外层括号之后的列定义文本
     */
    private record CreateTable(int version, String name, String ddl) {
    }
}
