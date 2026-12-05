package com.mouhin.family.tree.web.integration;

import com.mouhin.family.tree.application.service.FamilyUserNodeApplicationService;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自动账号并发开通集成测试。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@SpringBootTest(properties = {
        "spring.session.store-type=none",
        "spring.task.scheduling.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:node_account_concurrency_test;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("h2")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class NodeAccountProvisionConcurrencyIntegrationTest {

    private static final long FAMILY_ID = 930000L;
    private static final long FIRST_NODE_ID = 930001L;
    private static final long SECOND_NODE_ID = 930002L;
    private static final String NODE_NAME = "并发同名节点";
    private static final String FIRST_FALLBACK_USERNAME = "fp_" + FIRST_NODE_ID;
    private static final String SECOND_FALLBACK_USERNAME = "fp_" + SECOND_NODE_ID;

    private final FamilyUserNodeApplicationService familyUserNodeApplicationService;
    private final FamilyNodeRepository familyNodeRepository;
    private final JdbcTemplate jdbcTemplate;

    NodeAccountProvisionConcurrencyIntegrationTest(
            FamilyUserNodeApplicationService familyUserNodeApplicationService,
            FamilyNodeRepository familyNodeRepository,
            JdbcTemplate jdbcTemplate) {
        this.familyUserNodeApplicationService = familyUserNodeApplicationService;
        this.familyNodeRepository = familyNodeRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("INSERT INTO family_node (id, family_id, user_id, name, generation) VALUES "
                + "(?, ?, 1, ?, 1), (?, ?, 1, ?, 1)", FIRST_NODE_ID, FAMILY_ID, NODE_NAME,
                SECOND_NODE_ID, FAMILY_ID, NODE_NAME);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM family_user_node WHERE family_id = ?", FAMILY_ID);
        jdbcTemplate.update("DELETE FROM family_member WHERE family_id = ?", FAMILY_ID);
        jdbcTemplate.update("DELETE FROM account WHERE username IN (?, ?, ?)",
                NODE_NAME, FIRST_FALLBACK_USERNAME, SECOND_FALLBACK_USERNAME);
        jdbcTemplate.update("DELETE FROM family_node WHERE id IN (?, ?)", FIRST_NODE_ID, SECOND_NODE_ID);
    }

    @Test
    void concurrentSameNameNodes_retryWithSavepointAndCommitBothBindings() throws Exception {
        FamilyNode firstNode = familyNodeRepository.findById(FIRST_NODE_ID);
        FamilyNode secondNode = familyNodeRepository.findById(SECOND_NODE_ID);
        assertNotNull(firstNode);
        assertNotNull(secondNode);

        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                2,
                2,
                0L,
                TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(2),
                Thread.ofPlatform().name("node-account-provision-", 0).factory());
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Long>> results = new ArrayList<>(2);

        try {
            results.add(executor.submit(() -> provisionAfterStart(firstNode, ready, start)));
            results.add(executor.submit(() -> provisionAfterStart(secondNode, ready, start)));
            assertTrue(ready.await(5L, TimeUnit.SECONDS), "两个开通线程应同时就绪");
            start.countDown();

            Long firstUserId = results.get(0).get(15L, TimeUnit.SECONDS);
            Long secondUserId = results.get(1).get(15L, TimeUnit.SECONDS);
            assertNotEquals(firstUserId, secondUserId);
            assertBindingAndMembership(firstUserId, FIRST_NODE_ID);
            assertBindingAndMembership(secondUserId, SECOND_NODE_ID);

            int sameNameAccounts = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM account WHERE username = ? AND is_auto_account = TRUE",
                    Integer.class, NODE_NAME);
            int fallbackAccounts = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM account WHERE username IN (?, ?) AND is_auto_account = TRUE",
                    Integer.class, FIRST_FALLBACK_USERNAME, SECOND_FALLBACK_USERNAME);
            assertEquals(1, sameNameAccounts, "同名用户名只能由一个账号占用");
            assertEquals(1, fallbackAccounts, "冲突账号应使用节点ID兜底用户名提交");
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5L, TimeUnit.SECONDS), "开通线程应及时退出");
        }
    }

    private Long provisionAfterStart(FamilyNode node, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5L, TimeUnit.SECONDS)) {
            throw new IllegalStateException("等待并发开通启动超时");
        }
        return familyUserNodeApplicationService.provisionAndBindNodeAccount(node);
    }

    private void assertBindingAndMembership(Long userId, long nodeId) {
        Integer bindingCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM family_user_node WHERE family_id = ? AND user_id = ? AND node_id = ?",
                Integer.class, FAMILY_ID, userId, nodeId);
        Integer memberCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM family_member WHERE family_id = ? AND user_id = ?",
                Integer.class, FAMILY_ID, userId);
        assertEquals(1, bindingCount, "账号与节点绑定应提交");
        assertEquals(1, memberCount, "账号家族成员关系应提交");
    }
}
