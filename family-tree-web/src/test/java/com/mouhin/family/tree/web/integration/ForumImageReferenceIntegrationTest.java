package com.mouhin.family.tree.web.integration;

import com.mouhin.family.tree.domain.repository.ForumRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 论坛配图引用查询集成测试。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@SpringBootTest(properties = {
        "spring.session.store-type=none",
        "spring.task.scheduling.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:forum_image_reference_test;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("h2")
@Transactional
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class ForumImageReferenceIntegrationTest {

    private static final long FAMILY_ID = 9100L;
    private static final long OTHER_FAMILY_ID = 9101L;
    private static final String IMAGE_URL = "/api/photo/9100/1_forum.jpg";

    private final ForumRepository forumRepository;
    private final JdbcTemplate jdbcTemplate;

    ForumImageReferenceIntegrationTest(
            ForumRepository forumRepository,
            JdbcTemplate jdbcTemplate) {
        this.forumRepository = forumRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Test
    void matchesTopicReferenceInCurrentFamily() {
        saveTopic(9200L, FAMILY_ID, "<img src=\"" + IMAGE_URL + "\">");

        assertTrue(forumRepository.existsImageReference(FAMILY_ID, IMAGE_URL));
        assertFalse(forumRepository.existsImageReference(OTHER_FAMILY_ID, IMAGE_URL));
    }

    @Test
    void matchesReplyReferenceInCurrentFamily() {
        saveTopic(9210L, FAMILY_ID, "普通主题");
        saveReply(9220L, 9210L, FAMILY_ID, "<img src=\"" + IMAGE_URL + "\">");

        assertTrue(forumRepository.existsImageReference(FAMILY_ID, IMAGE_URL));
        assertFalse(forumRepository.existsImageReference(OTHER_FAMILY_ID, IMAGE_URL));
    }

    @Test
    void rejectsUnreferencedImage() {
        saveTopic(9230L, FAMILY_ID, "普通主题");
        saveReply(9240L, 9230L, FAMILY_ID, "普通回复");

        assertFalse(forumRepository.existsImageReference(FAMILY_ID, IMAGE_URL));
    }

    private void saveTopic(Long id, Long familyId, String content) {
        jdbcTemplate.update("INSERT INTO family_forum_topic "
                        + "(id, family_id, user_id, username, title, content) VALUES (?, ?, ?, ?, ?, ?)",
                id, familyId, 1L, "测试用户", "测试主题", content);
    }

    private void saveReply(Long id, Long topicId, Long familyId, String content) {
        jdbcTemplate.update("INSERT INTO family_forum_reply "
                        + "(id, topic_id, family_id, user_id, username, content) VALUES (?, ?, ?, ?, ?, ?)",
                id, topicId, familyId, 1L, "测试用户", content);
    }
}
