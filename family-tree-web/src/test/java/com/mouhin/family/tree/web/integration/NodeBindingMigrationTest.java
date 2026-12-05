package com.mouhin.family.tree.web.integration;

import com.mouhin.family.tree.domain.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 节点绑定唯一约束的 H2 集成测试。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@SpringBootTest(properties = {
        "spring.session.store-type=none",
        "spring.task.scheduling.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:node_binding_test;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("h2")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class NodeBindingMigrationTest {

    private static final long FAMILY_ID = 910L;
    private static final long NODE_ID = 910L;

    private final JdbcTemplate jdbcTemplate;
    private final NotificationRepository notificationRepository;

    NodeBindingMigrationTest(
            JdbcTemplate jdbcTemplate,
            NotificationRepository notificationRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.notificationRepository = notificationRepository;
    }

    @Test
    void markAsReadRequiresNotificationOwner() {
        jdbcTemplate.update("INSERT INTO notification (id, family_id, user_id, title, notification_type, is_read) "
                + "VALUES (910, 910, 910, '测试通知', 'SYSTEM', 0)");

        notificationRepository.markAsRead(910L, 911L);
        assertEquals(Boolean.FALSE, jdbcTemplate.queryForObject(
                "SELECT is_read FROM notification WHERE id = 910", Boolean.class));

        notificationRepository.markAsRead(910L, 910L);
        assertEquals(Boolean.TRUE, jdbcTemplate.queryForObject(
                "SELECT is_read FROM notification WHERE id = 910", Boolean.class));
    }

    @Test
    void familyNodePairIsUniqueWhileSameNodeInOtherFamilyIsAllowed() {
        jdbcTemplate.update("INSERT INTO account (id, username, password_hash) VALUES (910, 'binding-a', 'test'), "
                + "(911, 'binding-b', 'test'), (912, 'binding-c', 'test')");
        jdbcTemplate.update("INSERT INTO family (id, name, invite_code, creator_id) VALUES "
                + "(910, '绑定测试甲', 'BIND910', 910), (911, '绑定测试乙', 'BIND911', 911)");
        jdbcTemplate.update("INSERT INTO family_member (family_id, user_id, role) VALUES "
                + "(910, 910, 'MEMBER'), (910, 911, 'MEMBER'), (911, 912, 'MEMBER')");
        jdbcTemplate.update("INSERT INTO family_user_node (family_id, user_id, node_id) VALUES (910, 910, 910)");

        assertThrows(DuplicateKeyException.class, () -> jdbcTemplate.update(
                "INSERT INTO family_user_node (family_id, user_id, node_id) VALUES (910, 911, 910)"));
        jdbcTemplate.update("INSERT INTO family_user_node (family_id, user_id, node_id) VALUES (911, 912, 910)");

        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM family_user_node WHERE node_id = 910", Integer.class));
    }
}
