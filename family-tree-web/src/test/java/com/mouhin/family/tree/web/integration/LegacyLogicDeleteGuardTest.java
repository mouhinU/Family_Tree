package com.mouhin.family.tree.web.integration;

import com.baomidou.mybatisplus.annotation.TableName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 存量表逻辑删除护栏（AGENTS.md §0.3「逻辑删除」行、ADR-006「已知隐患」、台账 G16 处置条件 ④）。
 * <p>
 * {@code family-tree-web/src/main/resources/application.yml} 预置了全局
 * {@code mybatis-plus.global-config.db-config.logic-delete-field: deleted}。该配置的触发点是 <b>DO 的字段名</b>而非列名，
 * 因此任何人给 34 张存量表之一的 DO 顺手补一个 {@code deleted} 字段，该表的全部 MyBatis-Plus 查询就会
 * <b>静默</b>追加 {@code deleted = 0}、{@code deleteById} 静默改写为 UPDATE——无需注解、无需评审提示。
 * ADR-006 把该形态列为"需点名授权的破坏性改造"，但此前只有分册文字兜底，本类把它转为 {@code ./mvnw verify} 硬拦截：
 * <ul>
 *   <li>{@link #noDataObjectEnablesLogicDeleteSilently()}：表绑定 DO 不得出现 {@code deleted} 字段，
 *       除非该表已进入 {@link #LOGIC_DELETE_ALLOWLIST}；</li>
 *   <li>{@link #allowlistedTableMustCarryIsDeletedColumnInBothDialects()}：白名单不是口头豁免——列入者必须在
 *       h2 与 mysql 两侧都确有给该表加 {@code is_deleted} 的迁移；</li>
 *   <li>{@link #allowlistedTableMustDeclareDeletedFieldOnItsDataObject()}：反向成对——列入白名单的表若 DO 未
 *       声明 {@code deleted} 字段，即 ADR-006 禁止的"只加列不加字段"半套形态（列存在而 MyBatis-Plus 不识别）；</li>
 *   <li>{@link #detectorFlagsSampleClassWithDeletedField()}：以探针类反证两个探测器非恒真（字段探测与
 *       迁移侧 {@code is_deleted} 探测各一组），与同址的 {@code MigrationConventionTest} 基线期反证同一验收口径
 *       （否则"零命中"可能只是扫描没跑）。</li>
 * </ul>
 * <p>
 * 白名单自 V49（2026-12-09，台账 G16 逻辑删除启用批）起为非空：9 张「有删除路径 + 无唯一索引 + 删除非数据销毁
 * 语义」的内容表。其余 25 张表的排除理由逐条写在 V49 迁移头注释与 AGENTS.md C1「存量表口径」，加表仍须点名授权
 * 并按本类要求补齐双侧迁移与 DO 字段。
 * <p>
 * 本类落在 {@code family-tree-web}（继承根 pom 覆盖率阈值 {@code 0.00}，只报告），故不动四个门禁模块的棘轮余量；
 * 不启 Spring 容器，纯 classpath 扫描。
 *
 * @author Family-Tree
 * @date 2026-12-09
 */
class LegacyLogicDeleteGuardTest {

    /** DO 的物理位置（AGENTS.md D5：DO 只允许在 {@code infrastructure.persistence.entity}）。 */
    private static final String DO_PACKAGE = "com.mouhin.family.tree.infrastructure.persistence.entity";

    /** 取证 2026-12-09：34 个带 {@code @TableName} 的 DO，与迁移集 34 张表逐名等集；不符即扫描空转。 */
    private static final int TABLE_BOUND_DATA_OBJECT_COUNT = 34;

    /**
     * 启用逻辑删除的表白名单。<b>加表即留痕</b>：须经点名授权，并同步补齐双侧 {@code is_deleted} 迁移
     * （由 {@link #allowlistedTableMustCarryIsDeletedColumnInBothDialects()} 拦截）与 DO 的 {@code deleted}
     * 字段（由 {@link #allowlistedTableMustDeclareDeletedFieldOnItsDataObject()} 拦截）。
     * 现值取自 V49（2026-12-09，台账 G16 逻辑删除启用批），与两侧迁移脚本的补列集合须逐名等集。
     */
    private static final Set<String> LOGIC_DELETE_ALLOWLIST = Set.of(
            "family_photo", "family_photo_tag", "family_forum_topic", "family_forum_reply", "family_message",
            "notification", "family_anniversary", "family_event", "family_memorial_message");

    /** 白名单规模取证（2026-12-09）：与 V49 两侧脚本的 {@code ADD COLUMN is_deleted} 条数一致，防空转。 */
    private static final int LOGIC_DELETE_ALLOWLIST_SIZE = 9;

    /** V49 未纳入、且全仓无 {@code is_deleted} 迁移的表，作迁移侧探测器的反证样本。 */
    private static final String TABLE_WITHOUT_IS_DELETED = "family_node";

    /** 全局 {@code logic-delete-field} 的触发字段名（红线 #7 要求 POJO 侧不带 {@code is} 前缀，故仅此一种形态）。 */
    private static final String LOGIC_DELETE_FIELD = "deleted";

    /** 迁移脚本中该表的 ALTER 语句体内出现该列名，即视为已声明逻辑删除列。 */
    private static final Pattern IS_DELETED_COLUMN = Pattern.compile("(?i)\\bis_deleted\\b");

    private static final String DIALECT_H2 = "h2";
    private static final String DIALECT_MYSQL = "mysql";

    private final PathMatchingResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();

    @Test
    void noDataObjectEnablesLogicDeleteSilently() throws ClassNotFoundException {
        List<String> violations = new ArrayList<>();
        for (Class<?> type : tableBoundDataObjects()) {
            String table = tableName(type);
            if (declaresLogicDeleteField(type) && !LOGIC_DELETE_ALLOWLIST.contains(table)) {
                violations.add(type.getSimpleName() + " -> " + table);
            }
        }

        assertEquals(List.of(), violations,
                "这些存量表的 DO 出现了 " + LOGIC_DELETE_FIELD + " 字段：经全局 logic-delete-field，该表查询会静默追加"
                        + " deleted = 0、deleteById 静默变 UPDATE。启用属 ADR-006 需点名授权的破坏性改造，"
                        + "须逐表评估删除路径、唯一约束复活流与自定义 SQL 绕过面后加入白名单并补双侧迁移");
    }

    @Test
    void allowlistedTableMustCarryIsDeletedColumnInBothDialects() throws IOException {
        assertEquals(LOGIC_DELETE_ALLOWLIST_SIZE, LOGIC_DELETE_ALLOWLIST.size(),
                "白名单规模与 V49 取证值不符：该循环的通过不再证明任何事，须同步改本常量与两侧迁移");
        for (String table : LOGIC_DELETE_ALLOWLIST) {
            for (String dialect : List.of(DIALECT_H2, DIALECT_MYSQL)) {
                assertTrue(declaresIsDeletedColumn(table, dialect),
                        dialect + " 侧没有为表 " + table + " 声明 is_deleted 列的迁移，白名单不能只有 DO 侧字段");
            }
        }
    }

    @Test
    void allowlistedTableMustDeclareDeletedFieldOnItsDataObject() throws ClassNotFoundException {
        assertEquals(LOGIC_DELETE_ALLOWLIST_SIZE, LOGIC_DELETE_ALLOWLIST.size(), "白名单规模须与取证值一致");
        Set<String> declared = new LinkedHashSet<>();
        for (Class<?> type : tableBoundDataObjects()) {
            if (declaresLogicDeleteField(type)) {
                declared.add(tableName(type));
            }
        }
        assertEquals(LOGIC_DELETE_ALLOWLIST, declared,
                "白名单与「DO 声明了 deleted 字段的表」必须等集：只加列不加字段属 ADR-006 禁止的半套形态"
                        + "（列存在而 MyBatis-Plus 按字段名识别，该表仍是物理删除），只加字段不列则属静默启用");
    }

    @Test
    void detectorFlagsSampleClassWithDeletedField() throws IOException {
        assertTrue(declaresLogicDeleteField(ProbeWithDeletedField.class),
                "探针类含 " + LOGIC_DELETE_FIELD + " 字段却未被判出，说明探测恒假，本护栏的零命中结论不可信");
        assertFalse(declaresLogicDeleteField(ProbeWithoutDeletedField.class),
                "探针类不含 " + LOGIC_DELETE_FIELD + " 字段却被判出，说明探测把相近命名的字段也算命中");
        for (String dialect : List.of(DIALECT_H2, DIALECT_MYSQL)) {
            assertTrue(declaresIsDeletedColumn("family_photo", dialect),
                    dialect + " 侧的 is_deleted 迁移探测器对已纳入批的表判假，说明该探测恒假");
            assertFalse(declaresIsDeletedColumn(TABLE_WITHOUT_IS_DELETED, dialect),
                    dialect + " 侧对 " + TABLE_WITHOUT_IS_DELETED + " 判真，说明探测器把无关语句也算命中");
        }
    }

    /** 正例探针：字段名恰为全局配置的触发名。 */
    static class ProbeWithDeletedField {
        private Integer deleted;
    }

    /** 反例探针：名称相近但不触发（{@code deleteFlag}）与存量审计列同族（{@code createTime}）。 */
    static class ProbeWithoutDeletedField {
        private Integer deleteFlag;
        private LocalDateTime createTime;
    }

    private boolean declaresLogicDeleteField(Class<?> type) {
        for (Field field : type.getDeclaredFields()) {
            if (LOGIC_DELETE_FIELD.equals(field.getName())) {
                return true;
            }
        }
        return false;
    }

    private List<Class<?>> tableBoundDataObjects() throws ClassNotFoundException {
        List<Class<?>> types = new ArrayList<>();
        for (BeanDefinition candidate : scanDataObjects()) {
            types.add(Class.forName(candidate.getBeanClassName()));
        }
        assertEquals(TABLE_BOUND_DATA_OBJECT_COUNT, types.size(),
                "扫描到的表绑定 DO 数与取证值不符，classpath 定位可能失效，本类断言将退化为空转");
        return types;
    }

    private Set<BeanDefinition> scanDataObjects() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(TableName.class));
        return scanner.findCandidateComponents(DO_PACKAGE);
    }

    private String tableName(Class<?> type) {
        TableName annotation = type.getAnnotation(TableName.class);
        assertFalse(annotation == null || annotation.value().isBlank(),
                type.getName() + " 未显式声明 @TableName 值，表名依赖类名推导，不在本护栏口径内");
        return annotation.value().toLowerCase(Locale.ROOT);
    }

    private boolean declaresIsDeletedColumn(String table, String dialect) throws IOException {
        Pattern alterOnTable =
                Pattern.compile("(?is)\\balter\\s+table\\s+`?" + Pattern.quote(table) + "`?\\b[^;]*;");
        for (Resource resource : resourceResolver.getResources("classpath:db/migration/" + dialect + "/*.sql")) {
            String script = read(resource);
            for (Matcher matcher = alterOnTable.matcher(script); matcher.find();) {
                if (IS_DELETED_COLUMN.matcher(matcher.group()).find()) {
                    return true;
                }
            }
        }
        return false;
    }

    private String read(Resource resource) {
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("无法读取迁移脚本：" + resource.getDescription(), e);
        }
    }
}
