package com.mouhin.family.tree.web.integration;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.mouhin.family.tree.common.util.OperatorContextHolder;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyPhotoDO;
import com.mouhin.family.tree.infrastructure.persistence.mapper.FamilyPhotoMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 审计列 {@code creator} / {@code modifier} 在真实 SQL 上的生效证明（ADR-008、台账 G34）。
 * <p>
 * {@code AuditFieldMetaObjectHandlerTest} 只判"处理器被调用时做了什么"，本类补上它无法回答的那一半——
 * MyBatis-Plus 是否<b>真的</b>把这个 {@code MetaObjectHandler} Bean 接进了 {@code insert} / {@code updateById}
 * 的写路径。该接线有两个静默失效点：DO 的审计列缺 {@code fill} 标注时 {@code TableInfo.isWithInsertFill()}
 * 为假、处理器根本不被调用（首轮即以此暴露，当时三例全部读到 sys）；以及 {@code update(null, wrapper)}
 * 不携带实体、{@code updateFill} 不被回调。
 * <p>
 * 最后一例不是断言"应当如此"，而是把已知缺口钉成可复核事实：{@code update(null, wrapper)} 的这类更新点
 * <b>不会</b>刷新 {@code modifier}。全仓该形态的调用点计数见 ADR-008 与本批文档；一旦日后改为携带实体的写法，
 * 该例会转红并提示重新取证。
 *
 * @author Family-Tree
 * @date 2026-12-09
 */
@SpringBootTest(properties = {
        "spring.session.store-type=none",
        "spring.task.scheduling.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:audit_fill_test;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("h2")
@Transactional
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class AuditFieldFillPersistenceTest {

    private static final Long FIRST_OPERATOR_ID = 7L;
    private static final Long SECOND_OPERATOR_ID = 8L;
    private static final String FIRST_OPERATOR = "7";
    private static final String SECOND_OPERATOR = "8";
    private static final Long TEST_FAMILY_ID = 9201L;
    private static final Long TEST_ACCOUNT_ID = 9202L;
    private static final String DATABASE_DEFAULT_OPERATOR = "sys";

    /** 允许拼进探针 SQL 的列名白名单（红线 #6 的动态列名口径）。 */
    private static final Set<String> RAW_COLUMNS = Set.of("creator", "modifier", "title");

    private final FamilyPhotoMapper photoMapper;
    private final JdbcTemplate jdbcTemplate;

    AuditFieldFillPersistenceTest(FamilyPhotoMapper photoMapper, JdbcTemplate jdbcTemplate) {
        this.photoMapper = photoMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    @AfterEach
    void clearOperator() {
        OperatorContextHolder.clear();
    }

    @Test
    void insertWritesTheBoundOperatorIntoBothAuditColumns() {
        OperatorContextHolder.set(FIRST_OPERATOR_ID);

        Long id = insertPhoto();

        assertEquals(FIRST_OPERATOR, rawColumn(id, "creator"), "新增数据的 creator 应是当前登录人账号 ID");
        assertEquals(FIRST_OPERATOR, rawColumn(id, "modifier"));
    }

    @Test
    void insertWithoutAnOperatorWritesTheSystemPlaceholder() {
        Long id = insertPhoto();

        assertEquals(DATABASE_DEFAULT_OPERATOR, rawColumn(id, "creator"),
                "定时任务与系统写入不得被记成某个用户；带 fill 的列无条件进 INSERT，故由填充器写出与默认值同形的 sys");
        assertEquals(DATABASE_DEFAULT_OPERATOR, rawColumn(id, "modifier"));
    }

    @Test
    void updateByIdRefreshesModifierButNeverCreator() {
        OperatorContextHolder.set(FIRST_OPERATOR_ID);
        Long id = insertPhoto();

        OperatorContextHolder.set(SECOND_OPERATOR_ID);
        FamilyPhotoDO photo = photoMapper.selectById(id);
        photo.setTitle("改名后的标题");
        photoMapper.updateById(photo);

        assertEquals(FIRST_OPERATOR, rawColumn(id, "creator"), "creator 插入后不得改写");
        assertEquals(SECOND_OPERATOR, rawColumn(id, "modifier"), "更新即把 modifier 刷成操作业务的用户 ID");
    }

    @Test
    void wrapperUpdateWithoutEntityLeavesModifierStale() {
        OperatorContextHolder.set(FIRST_OPERATOR_ID);
        Long id = insertPhoto();

        OperatorContextHolder.set(SECOND_OPERATOR_ID);
        photoMapper.update(null, new LambdaUpdateWrapper<FamilyPhotoDO>()
                .eq(FamilyPhotoDO::getId, id)
                .set(FamilyPhotoDO::getTitle, "wrapper 改的标题"));

        assertEquals("wrapper 改的标题", rawColumn(id, "title"), "该写法本身要生效，否则本例只是空转");
        assertEquals(FIRST_OPERATOR, rawColumn(id, "modifier"),
                "update(null, wrapper) 不带实体，MyBatis-Plus 不调用 updateFill，modifier 停在插入值——已知缺口，见 ADR-008");
    }

    @Test
    void systemUpdateKeepsTheHumanOperatorInsteadOfNullingItOut() {
        OperatorContextHolder.set(FIRST_OPERATOR_ID);
        Long id = insertPhoto();

        OperatorContextHolder.clear();
        FamilyPhotoDO photo = photoMapper.selectById(id);
        photo.setTitle("系统作业改的标题");
        photoMapper.updateById(photo);

        assertEquals(FIRST_OPERATOR, rawColumn(id, "modifier"),
                "modifier 无条件进 SET：无登录态时留 null 会当场违反 NOT NULL，把已装载的旧值写回才既保住人也保住写入");
    }

    private Long insertPhoto() {
        FamilyPhotoDO photo = new FamilyPhotoDO();
        photo.setFamilyId(TEST_FAMILY_ID);
        photo.setUserId(TEST_ACCOUNT_ID);
        photo.setUsername("audit-fill-probe");
        photo.setTitle("审计填充用例");
        photo.setPhotoUrl("/uploads/audit-probe.png");
        photoMapper.insert(photo);
        return photo.getId();
    }

    /** 绕过 MyBatis-Plus 的映射直接读物理列，判定真正落库的值；列名按红线 #6 走白名单。 */
    private String rawColumn(Long id, String column) {
        assertTrue(RAW_COLUMNS.contains(column), "探针只允许读取已知列");
        return jdbcTemplate.queryForObject("SELECT " + column + " FROM family_photo WHERE id = ?",
                String.class, id);
    }
}
