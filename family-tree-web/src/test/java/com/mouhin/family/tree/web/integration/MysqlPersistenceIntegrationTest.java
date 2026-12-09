package com.mouhin.family.tree.web.integration;

import com.mouhin.family.tree.common.enums.MenuKeyEnum;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyUserNode;
import com.mouhin.family.tree.domain.entity.Menu;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyUserNodeRepository;
import com.mouhin.family.tree.domain.repository.MenuRepository;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MySQL 8 真实 Flyway 迁移与代表性仓储集成测试。
 *
 * <p>默认 H2 全量测试跳过此类；CI 通过 MYSQL_IT_ENABLED=true 显式启用。</p>
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@EnabledIfEnvironmentVariable(named = "MYSQL_IT_ENABLED", matches = "true")
@SpringBootTest(properties = {
        "spring.session.store-type=none",
        "spring.task.scheduling.enabled=false"
})
@ActiveProfiles("mysql")
@Transactional
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class MysqlPersistenceIntegrationTest {

    private static final String LATEST_MIGRATION_VERSION = "49";

    /** V48 存量对齐批覆盖的业务表数（不含 {@code flyway_schema_history}）。 */
    private static final int ALIGNED_TABLE_COUNT = 34;

    /** V49 逻辑删除启用批覆盖的表数（台账 G16，与 {@code LegacyLogicDeleteGuardTest} 白名单等集）。 */
    private static final int LOGIC_DELETE_TABLE_COUNT = 9;
    private static final String REMOVED_ADD_ROOT_MENU_KEY = "ADD_ROOT";
    private static final int MENU_COUNT = 22;
    private static final int ROLE_GRANT_COUNT = 64;

    private final Flyway flyway;
    private final JdbcTemplate jdbcTemplate;
    private final MenuRepository menuRepository;
    private final FamilyUserNodeRepository familyUserNodeRepository;
    private final FamilyNodeRepository familyNodeRepository;

    MysqlPersistenceIntegrationTest(
            Flyway flyway,
            JdbcTemplate jdbcTemplate,
            MenuRepository menuRepository,
            FamilyUserNodeRepository familyUserNodeRepository,
            FamilyNodeRepository familyNodeRepository) {
        this.flyway = flyway;
        this.jdbcTemplate = jdbcTemplate;
        this.menuRepository = menuRepository;
        this.familyUserNodeRepository = familyUserNodeRepository;
        this.familyNodeRepository = familyNodeRepository;
    }

    @Test
    void mysqlFlywayAppliesAllMigrationsAndMenuSeeds() {
        MigrationInfo current = flyway.info().current();
        assertNotNull(current);
        assertEquals(LATEST_MIGRATION_VERSION, current.getVersion().getVersion());
        assertEquals(MigrationState.SUCCESS, current.getState());
        assertEquals(Integer.valueOf(1), jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = ? AND success = 1",
                Integer.class, LATEST_MIGRATION_VERSION));
        assertEquals(Integer.valueOf(MENU_COUNT), jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM menu", Integer.class));
        assertEquals(Integer.valueOf(ROLE_GRANT_COUNT), jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM role_menu", Integer.class));
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'family_user_node' "
                        + "AND index_name = 'uk_user_node_family_node' AND non_unique = 0",
                Integer.class) > 0);
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'family_relation' "
                        + "AND index_name = 'uk_relation_family_directed' AND non_unique = 0",
                Integer.class) > 0);
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'family_relation' "
                        + "AND index_name = 'uk_relation_family_spouse' AND non_unique = 0",
                Integer.class) > 0);
        assertEquals("0", jdbcTemplate.queryForObject(
                "SELECT column_default FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'family_node' AND column_name = 'version'",
                String.class));
    }

    /**
     * V48 存量对齐批与 V49 逻辑删除启用批在真实 MySQL 8 上的落库形态（H2 侧由 MigrationConventionTest、
     * {@code LegacyLogicDeleteGuardTest} 与 {@code LogicDeletePersistenceTest} 覆盖）。
     */
    @Test
    void legacyAuditColumnsAlignedOnRealMysql() {
        assertEquals(Integer.valueOf(ALIGNED_TABLE_COUNT), jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT table_name) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND column_name = 'gmt_create'",
                Integer.class), "34 张业务表应全部完成 create_time 更名");
        assertEquals(Integer.valueOf(0), jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND column_name IN ('create_time', 'update_time')",
                Integer.class), "更名后不应残留旧时间列名");
        assertEquals(Integer.valueOf(ALIGNED_TABLE_COUNT), jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT table_name) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND column_name = 'creator' AND data_type = 'varchar'",
                Integer.class), "creator 应为 varchar 审计列");
        assertEquals(Integer.valueOf(LOGIC_DELETE_TABLE_COUNT), jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT table_name) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND column_name = 'is_deleted'",
                Integer.class), "V49 按表启用逻辑删除，仅白名单的 9 张内容表应有 is_deleted 列");
        assertEquals(Integer.valueOf(LOGIC_DELETE_TABLE_COUNT), jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND column_name = 'is_deleted' "
                        + "AND data_type = 'tinyint' AND column_type = 'tinyint unsigned' "
                        + "AND is_nullable = 'NO' AND column_default = '0'",
                Integer.class), "is_deleted 必须是 NOT NULL DEFAULT 0，否则历史行会被 deleted = 0 过滤成查不到");
    }

    @Test
    void menuRepositoryReturnsSeededMenusInRenderOrder() {
        List<Menu> menus = menuRepository.findAllEnabled();

        assertEquals(MENU_COUNT, menus.size());
        assertEquals(MenuKeyEnum.HOME.getCode(), menus.getFirst().getMenuKey());
        assertEquals(MenuKeyEnum.FAMILY_PORTAL.getCode(), menus.get(1).getMenuKey());
        assertEquals(MenuKeyEnum.FAMILY_SWITCH.getCode(), menus.get(2).getMenuKey());
        assertEquals(MenuKeyEnum.ADMIN.getCode(), menus.getLast().getMenuKey());
        assertFalse(menus.stream().anyMatch(menu -> REMOVED_ADD_ROOT_MENU_KEY.equals(menu.getMenuKey())));
    }

    @Test
    void bindingRepositoryPersistsAndEnforcesFamilyScopedNodeUniqueness() {
        FamilyUserNode saved = saveBinding(1001L, 2001L, 3001L);
        assertNotNull(saved.getId());
        assertTrue(familyUserNodeRepository.findByFamilyIdAndNodeId(1001L, 3001L).isBoundTo(3001L));
        assertEquals(3001L, familyUserNodeRepository.findByFamilyIdAndUserId(1001L, 2001L).getNodeId());

        FamilyUserNode duplicate = new FamilyUserNode();
        duplicate.setFamilyId(1001L);
        duplicate.setUserId(2002L);
        duplicate.setNodeId(3001L);
        assertThrows(DuplicateKeyException.class, () -> familyUserNodeRepository.save(duplicate));

        FamilyUserNode otherFamily = saveBinding(1002L, 2003L, 3001L);
        assertNotNull(otherFamily.getId());
        assertFalse(saved.getId().equals(otherFamily.getId()));
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM family_user_node WHERE node_id = 3001", Integer.class));
    }

    @Test
    void relationUniqueKeysEnforceDirectedAndUnorderedIdentity() {
        saveRelation(1101L, 1001L, 2001L, 3001L, 3002L, 1);
        assertThrows(DuplicateKeyException.class, () ->
                saveRelation(1102L, 1001L, 2002L, 3001L, 3002L, 1));
        saveRelation(1103L, 1001L, 2002L, 3002L, 3001L, 1);

        saveRelation(1104L, 1001L, 2001L, 3001L, 3002L, 2);
        assertThrows(DuplicateKeyException.class, () ->
                saveRelation(1105L, 1001L, 2002L, 3002L, 3001L, 2));
        saveRelation(1106L, 1002L, 2003L, 3001L, 3002L, 2);
    }

    @Test
    void nodeRepositoryEnforcesOptimisticLockOnMySql() {
        jdbcTemplate.update("INSERT INTO family_node (id, family_id, user_id, name, generation, version) "
                + "VALUES (500001, 500001, 500001, '并发节点', 1, 0)");
        FamilyNode winner = familyNodeRepository.findById(500001L);
        FamilyNode stale = familyNodeRepository.findById(500001L);
        winner.setRemark("先写入的数据");
        stale.setRemark("过期数据");

        assertEquals(1, familyNodeRepository.update(winner));
        assertEquals(1, winner.getVersion());
        assertEquals(0, familyNodeRepository.update(stale));
        assertEquals("先写入的数据", jdbcTemplate.queryForObject(
                "SELECT remark FROM family_node WHERE id = 500001", String.class));

        FamilyNode generationSnapshot = familyNodeRepository.findById(500001L);
        generationSnapshot.setGeneration(2);
        assertEquals(1, familyNodeRepository.batchUpdateGeneration(List.of(generationSnapshot)));
        assertEquals(Integer.valueOf(2), jdbcTemplate.queryForObject(
                "SELECT version FROM family_node WHERE id = 500001", Integer.class));
    }

    private void saveRelation(Long relationId, Long familyId, Long userId,
                              Long fromNodeId, Long toNodeId, int relationType) {
        jdbcTemplate.update("INSERT INTO family_relation "
                        + "(id, family_id, user_id, from_node_id, to_node_id, relation_type, version) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 0)",
                relationId, familyId, userId, fromNodeId, toNodeId, relationType);
    }

    private FamilyUserNode saveBinding(Long familyId, Long userId, Long nodeId) {
        FamilyUserNode binding = new FamilyUserNode();
        binding.setFamilyId(familyId);
        binding.setUserId(userId);
        binding.setNodeId(nodeId);
        return familyUserNodeRepository.save(binding);
    }
}
