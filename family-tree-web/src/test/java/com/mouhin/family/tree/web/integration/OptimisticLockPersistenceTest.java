package com.mouhin.family.tree.web.integration;

import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 乐观锁与关系唯一约束的 H2 持久化集成测试。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@SpringBootTest(properties = {
        "spring.session.store-type=none",
        "spring.task.scheduling.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:optimistic_lock_test;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("h2")
@Transactional
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class OptimisticLockPersistenceTest {

    private static final Long FAMILY_ID = 9000L;
    private static final Long USER_ID = 9001L;

    private final JdbcTemplate jdbcTemplate;
    private final FamilyNodeRepository familyNodeRepository;
    private final FamilyRelationRepository familyRelationRepository;

    OptimisticLockPersistenceTest(
            JdbcTemplate jdbcTemplate,
            FamilyNodeRepository familyNodeRepository,
            FamilyRelationRepository familyRelationRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.familyNodeRepository = familyNodeRepository;
        this.familyRelationRepository = familyRelationRepository;
    }

    @Test
    void nodeUpdateIncrementsVersionAndRejectsStaleCopy() {
        insertNode(91001L, FAMILY_ID, USER_ID);
        FamilyNode first = familyNodeRepository.findById(91001L);
        FamilyNode stale = familyNodeRepository.findById(91001L);
        assertEquals(0, first.getVersion());

        first.setRemark("第一次修改");
        assertEquals(1, familyNodeRepository.update(first));
        assertEquals(1, first.getVersion());

        stale.setRemark("过期修改");
        assertEquals(0, familyNodeRepository.update(stale));
        assertEquals("第一次修改", jdbcTemplate.queryForObject(
                "SELECT remark FROM family_node WHERE id = 91001", String.class));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT version FROM family_node WHERE id = 91001", Integer.class));
    }

    /**
     * 批量世代更新必须使用读取快照版本，不能覆盖快照读取后的并发修改。
     */
    @Test
    void batchGenerationUpdateRejectsStaleSnapshotWithoutOverwriting() {
        insertNode(91601L, FAMILY_ID, USER_ID);
        FamilyNode stale = familyNodeRepository.findById(91601L);
        FamilyNode concurrent = familyNodeRepository.findById(91601L);
        concurrent.setRemark("并发修改");
        assertEquals(1, familyNodeRepository.update(concurrent));
        stale.setGeneration(2);

        assertEquals(0, familyNodeRepository.batchUpdateGeneration(List.of(stale)));
        assertEquals(Integer.valueOf(1), jdbcTemplate.queryForObject(
                "SELECT generation FROM family_node WHERE id = 91601", Integer.class));
        assertEquals("并发修改", jdbcTemplate.queryForObject(
                "SELECT remark FROM family_node WHERE id = 91601", String.class));
        assertEquals(Integer.valueOf(1), jdbcTemplate.queryForObject(
                "SELECT version FROM family_node WHERE id = 91601", Integer.class));
    }

    @Test
    void relationUpdateIncrementsVersionAndRejectsStaleCopy() {
        insertRelation(91101L, FAMILY_ID, USER_ID, 1L, 2L, 1);
        FamilyRelation first = familyRelationRepository.findById(91101L);
        FamilyRelation stale = familyRelationRepository.findById(91101L);
        assertEquals(0, first.getVersion());

        first.setMarriageOrder(1);
        assertEquals(1, familyRelationRepository.update(first));
        assertEquals(1, first.getVersion());

        stale.setMarriageOrder(2);
        assertEquals(0, familyRelationRepository.update(stale));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT marriage_order FROM family_relation WHERE id = 91101", Integer.class));
    }

    @Test
    void directedRelationRejectsSameFamilyDuplicateButAllowsReverse() {
        insertRelation(91201L, FAMILY_ID, USER_ID, 1L, 2L, 1);

        assertThrows(DuplicateKeyException.class, () ->
                insertRelation(91202L, FAMILY_ID, USER_ID + 1, 1L, 2L, 1));
        insertRelation(91203L, FAMILY_ID, USER_ID + 1, 2L, 1L, 1);
    }

    @Test
    void adoptionRelationRejectsSameFamilyDuplicate() {
        insertRelation(91301L, FAMILY_ID, USER_ID, 1L, 2L, 3);

        assertThrows(DuplicateKeyException.class, () ->
                insertRelation(91302L, FAMILY_ID, USER_ID + 1, 1L, 2L, 3));
    }

    @Test
    void spouseRelationRejectsReverseDuplicate() {
        insertRelation(91401L, FAMILY_ID, USER_ID, 1L, 2L, 2);

        assertThrows(DuplicateKeyException.class, () ->
                insertRelation(91402L, FAMILY_ID, USER_ID + 1, 2L, 1L, 2));
    }

    @Test
    void relationConstraintsAllowSameDirectedPairInDifferentFamilies() {
        insertRelation(91501L, FAMILY_ID, USER_ID, 1L, 2L, 1);
        insertRelation(91502L, FAMILY_ID + 1, USER_ID + 1, 1L, 2L, 1);

        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM family_relation WHERE id IN (91501, 91502)", Integer.class));
    }

    @Test
    void migrationRejectsDuplicateDirectedRelationsWithoutDeletingRows() throws Exception {
        try (Connection connection = DriverManager.getConnection(
                "jdbc:h2:mem:relation_migration_directed_test;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE family_relation ("
                    + "id BIGINT PRIMARY KEY, family_id BIGINT, relation_type INT, "
                    + "from_node_id BIGINT, to_node_id BIGINT)");
            statement.execute("INSERT INTO family_relation VALUES "
                    + "(1, 10, 1, 1, 2), (2, 10, 1, 1, 2)");

            assertThrows(Exception.class, () -> ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/h2/V47__unique_family_relation.sql")));

            assertEquals(List.of(1L, 2L), queryRelationIds(statement));
        }
    }

    @Test
    void migrationRejectsReverseDuplicateSpousesWithoutDeletingRows() throws Exception {
        try (Connection connection = DriverManager.getConnection(
                "jdbc:h2:mem:relation_migration_spouse_test;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE family_relation ("
                    + "id BIGINT PRIMARY KEY, family_id BIGINT, relation_type INT, "
                    + "from_node_id BIGINT, to_node_id BIGINT)");
            statement.execute("INSERT INTO family_relation VALUES "
                    + "(1, 10, 2, 1, 2), (2, 10, 2, 2, 1)");

            assertThrows(Exception.class, () -> ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/h2/V47__unique_family_relation.sql")));

            assertEquals(List.of(1L, 2L), queryRelationIds(statement));
        }
    }

    @Test
    void migrationKeepsNonConflictingRelations() throws Exception {
        try (Connection connection = DriverManager.getConnection(
                "jdbc:h2:mem:relation_migration_valid_test;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE family_relation ("
                    + "id BIGINT PRIMARY KEY, family_id BIGINT, relation_type INT, "
                    + "from_node_id BIGINT, to_node_id BIGINT)");
            statement.execute("INSERT INTO family_relation VALUES "
                    + "(1, 10, 1, 1, 2), (2, 10, 1, 2, 1), "
                    + "(3, 10, 2, 1, 2), (4, 11, 2, 1, 2)");

            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/h2/V47__unique_family_relation.sql"));

            assertEquals(List.of(1L, 2L, 3L, 4L), queryRelationIds(statement));
        }
    }

    private List<Long> queryRelationIds(Statement statement) throws Exception {
        List<Long> ids = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery("SELECT id FROM family_relation ORDER BY id")) {
            while (rows.next()) {
                ids.add(rows.getLong(1));
            }
        }
        return ids;
    }

    private void insertNode(Long nodeId, Long familyId, Long userId) {
        jdbcTemplate.update("INSERT INTO family_node (id, family_id, user_id, name, version) "
                + "VALUES (?, ?, ?, ?, 0)", nodeId, familyId, userId, "节点" + nodeId);
    }

    private void insertRelation(Long relationId, Long familyId, Long userId,
                                Long fromNodeId, Long toNodeId, Integer relationType) {
        jdbcTemplate.update("INSERT INTO family_relation "
                        + "(id, family_id, user_id, from_node_id, to_node_id, relation_type, version) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 0)",
                relationId, familyId, userId, fromNodeId, toNodeId, relationType);
    }
}
