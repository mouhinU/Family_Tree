package com.mouhin.family.tree.web.integration;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyNodeLinkDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyPhotoDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.InspectionSampleDO;
import com.mouhin.family.tree.infrastructure.persistence.mapper.FamilyNodeLinkMapper;
import com.mouhin.family.tree.infrastructure.persistence.mapper.FamilyPhotoMapper;
import com.mouhin.family.tree.infrastructure.persistence.mapper.PlatformInspectionMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 逻辑删除在真实 SQL 上的生效证明（AGENTS.md §0.3 逻辑删除行、ADR-006、台账 G16 启用批）。
 * <p>
 * {@code LegacyLogicDeleteGuardTest} 只判"哪些 DO 声明了 {@code deleted} 字段"，属静态口径；本类补上它无法回答的
 * 那一半——全局 {@code logic-delete-field} 是否<b>真的</b>把该表的 {@code deleteById} 改写成 UPDATE、把查询追加
 * {@code is_deleted = 0}，以及未纳入批的表是否<b>仍然</b>物理删除（后者是白名单的作用域反证：若全仓都被改写，
 * 说明配置生效范围与文档口径不符）。H2 以 {@code MODE=MySQL} 跑 Flyway 后的 V49 列形态，与 mysql 侧
 * {@code MysqlPersistenceIntegrationTest} 的 {@code information_schema} 断言互补。
 * <p>
 * 第四个用例覆盖裸 SQL 面：MyBatis-Plus 不重写 {@code @Select}，{@code PlatformInspectionMapper} 的巡检语句
 * 若漏掉显式 {@code is_deleted = 0}，已删照片会继续以"孤儿数据"形态出现在平台巡检样本里。
 *
 * @author Family-Tree
 * @date 2026-12-09
 */
@SpringBootTest(properties = {
        "spring.session.store-type=none",
        "spring.task.scheduling.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:logic_delete_test;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("h2")
@Transactional
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class LogicDeletePersistenceTest {

    /** 巡检样本上限，取足够覆盖测试内插入行数。 */
    private static final int SAMPLE_LIMIT = 200;

    /** 不存在的账号 ID，令照片进入"上传者账号不存在"的巡检样本。 */
    private static final Long MISSING_ACCOUNT_ID = 999999L;

    private static final Long TEST_FAMILY_ID = 9001L;
    private static final Long TEST_NODE_ID = 9101L;
    private static final int LINK_TYPE_VALUE = 1;
    private static final int LINK_SOURCE_VALUE = 1;

    private final FamilyPhotoMapper photoMapper;
    private final FamilyNodeLinkMapper nodeLinkMapper;
    private final PlatformInspectionMapper inspectionMapper;
    private final JdbcTemplate jdbcTemplate;

    LogicDeletePersistenceTest(FamilyPhotoMapper photoMapper, FamilyNodeLinkMapper nodeLinkMapper,
                              PlatformInspectionMapper inspectionMapper, JdbcTemplate jdbcTemplate) {
        this.photoMapper = photoMapper;
        this.nodeLinkMapper = nodeLinkMapper;
        this.inspectionMapper = inspectionMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Test
    void deleteByIdRewritesToUpdateOnAllowlistedTable() {
        Long id = insertPhoto();

        photoMapper.deleteById(id);

        assertNull(photoMapper.selectById(id), "白名单表的 selectById 应被追加 is_deleted = 0 而查不到");
        assertEquals(Integer.valueOf(1), physicalDeletedFlag(id),
                "deleteById 应改写为 UPDATE 保留物理行——返回 null 但行被删净，说明逻辑删除并未生效");
    }

    @Test
    void wrapperDeleteAndCountQueriesHonourLogicDelete() {
        Long id = insertPhoto();
        assertEquals(1L, livePhotoCount(), "插入后按 family_id 计数应含该行");

        photoMapper.delete(photoIdWrapper(id));

        assertEquals(Integer.valueOf(1), physicalDeletedFlag(id), "delete(wrapper) 同样应改写为 UPDATE");
        assertEquals(0L, livePhotoCount(), "selectCount 应被追加 is_deleted = 0，软删行不再计入");
    }

    @Test
    void nonAllowlistedTableIsStillPhysicallyDeleted() {
        FamilyNodeLinkDO link = new FamilyNodeLinkDO();
        link.setSrcFamilyId(TEST_FAMILY_ID);
        link.setSrcNodeId(TEST_NODE_ID);
        link.setDstFamilyId(TEST_FAMILY_ID);
        link.setDstNodeId(TEST_NODE_ID + 1);
        link.setLinkType(LINK_TYPE_VALUE);
        link.setSource(LINK_SOURCE_VALUE);
        nodeLinkMapper.insert(link);
        assertEquals(Integer.valueOf(1), physicalRowCount("family_node_link", link.getId()), "插入后物理行应在库中");

        nodeLinkMapper.deleteById(link.getId());

        assertEquals(Integer.valueOf(0), physicalRowCount("family_node_link", link.getId()),
                "family_node_link 有 uk_node_link，按 C1 不纳入本批，删除仍应是物理 DELETE");
    }

    @Test
    void inspectionSampleExcludesSoftDeletedPhoto() {
        Long id = insertPhoto();
        assertTrue(inspectionRefIds().contains(id), "上传者账号缺失的在册照片应进巡检样本");

        photoMapper.deleteById(id);

        assertFalse(inspectionRefIds().contains(id),
                "已软删的照片仍在巡检样本中，说明 PlatformInspectionMapper 的 @Select 漏了 is_deleted = 0");
    }

    private Long insertPhoto() {
        FamilyPhotoDO photo = new FamilyPhotoDO();
        photo.setFamilyId(TEST_FAMILY_ID);
        photo.setUserId(MISSING_ACCOUNT_ID);
        photo.setUsername("logic-delete-probe");
        photo.setTitle("逻辑删除用例");
        photo.setPhotoUrl("/uploads/probe.png");
        photoMapper.insert(photo);
        assertEquals(Integer.valueOf(0), physicalDeletedFlag(photo.getId()),
                "新增行未显式赋值 deleted，应由列的 NOT NULL DEFAULT 0 兜住，否则一插入即被过滤");
        return photo.getId();
    }

    private List<Long> inspectionRefIds() {
        return inspectionMapper.listAttachedOrphan(SAMPLE_LIMIT).stream().map(InspectionSampleDO::getRefId).toList();
    }

    private LambdaQueryWrapper<FamilyPhotoDO> photoIdWrapper(Long id) {
        return new LambdaQueryWrapper<FamilyPhotoDO>().eq(FamilyPhotoDO::getId, id);
    }

    private long livePhotoCount() {
        LambdaQueryWrapper<FamilyPhotoDO> wrapper =
                new LambdaQueryWrapper<FamilyPhotoDO>().eq(FamilyPhotoDO::getFamilyId, TEST_FAMILY_ID);
        return photoMapper.selectCount(wrapper);
    }

    /** 绕过 MyBatis-Plus 的改写，直接读物理列，判定删除形态。 */
    private Integer physicalDeletedFlag(Long id) {
        return jdbcTemplate.queryForObject(
                "SELECT is_deleted FROM family_photo WHERE id = ?", Integer.class, id);
    }

    private Integer physicalRowCount(String table, Long id) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE id = ?", Integer.class, id);
    }
}
