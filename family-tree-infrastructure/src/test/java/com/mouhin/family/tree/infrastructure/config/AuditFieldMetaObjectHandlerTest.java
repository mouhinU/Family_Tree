package com.mouhin.family.tree.infrastructure.config;

import com.mouhin.family.tree.common.util.OperatorContextHolder;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.InspectionSampleDO;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * {@link AuditFieldMetaObjectHandler} 的填充契约。
 * <p>
 * 该处理器决定了 {@code creator} / {@code modifier} 两列的可信度，故必须逐条锁定：有登录态时插入写两列、
 * 无登录态时写 {@code sys}（带 {@code fill} 的列无条件进 INSERT，留 null 即违反 NOT NULL）、
 * 调用方显式赋值优先于填充、更新只刷新 {@code modifier} 且必须覆盖读出的旧值、
 * 更新时无登录态则保留实体自带的旧值（系统作业不得把人类操作人冲成 sys）。
 * 无审计列的投影形态不得因该处理器抛异常。
 *
 * @author Family-Tree
 * @date 2026-12-09
 */
class AuditFieldMetaObjectHandlerTest {

    private static final Long OPERATOR_ID = 7L;
    private static final String OPERATOR = "7";
    private static final String OTHER_OPERATOR = "11";

    private AuditFieldMetaObjectHandler handler;

    @BeforeEach
    void createHandler() {
        handler = new AuditFieldMetaObjectHandler();
    }

    @AfterEach
    void clearContext() {
        OperatorContextHolder.clear();
    }

    @Test
    void insertFillWritesBothAuditColumnsFromTheBoundOperator() {
        OperatorContextHolder.set(OPERATOR_ID);
        MetaObject metaObject = SystemMetaObject.forObject(new FamilyDO());

        handler.insertFill(metaObject);

        assertEquals(OPERATOR, metaObject.getValue("creator"), "新增数据的 creator 应是当前登录人账号 ID");
        assertEquals(OPERATOR, metaObject.getValue("modifier"), "插入即首次修改，modifier 与 creator 同源");
    }

    @Test
    void insertFillFallsBackToTheSystemOperatorWithoutAnOperator() {
        MetaObject metaObject = SystemMetaObject.forObject(new FamilyDO());

        handler.insertFill(metaObject);

        assertEquals("sys", metaObject.getValue("creator"),
                "带 fill 的列会无条件进 INSERT 列表，留 null 即违反 NOT NULL，故未绑定时写数据库同款的 sys");
        assertEquals("sys", metaObject.getValue("modifier"));
    }

    @Test
    void insertFillKeepsTheCreatorSuppliedByTheCaller() {
        OperatorContextHolder.set(OPERATOR_ID);
        FamilyDO family = new FamilyDO();
        family.setCreator(OTHER_OPERATOR);
        MetaObject metaObject = SystemMetaObject.forObject(family);

        handler.insertFill(metaObject);

        assertEquals(OTHER_OPERATOR, metaObject.getValue("creator"), "回填与迁移场景由调用方给定创建人，填充器不得覆盖");
        assertEquals(OPERATOR, metaObject.getValue("modifier"));
    }

    @Test
    void updateFillOverwritesTheStaleModifierWithTheCurrentOperator() {
        OperatorContextHolder.set(OPERATOR_ID);
        FamilyDO family = new FamilyDO();
        family.setModifier("1");
        family.setCreator("1");
        MetaObject metaObject = SystemMetaObject.forObject(family);

        handler.updateFill(metaObject);

        assertEquals(OPERATOR, metaObject.getValue("modifier"), "modifier 语义是最后一次改这行的人，实体自带的旧值不得压过当前操作人");
        assertEquals("1", metaObject.getValue("creator"), "更新不得改写创建人");
    }

    @Test
    void updateFillKeepsTheLoadedModifierWithoutAnOperator() {
        FamilyDO family = new FamilyDO();
        family.setModifier(OTHER_OPERATOR);
        MetaObject metaObject = SystemMetaObject.forObject(family);

        handler.updateFill(metaObject);

        assertEquals(OTHER_OPERATOR, metaObject.getValue("modifier"),
                "系统作业不得把上一次的人类操作人冲成 sys，实体自带的旧值原样写回");
    }

    @Test
    void updateFillWritesSystemOperatorOnlyWhenTheEntityCarriesNoModifier() {
        MetaObject metaObject = SystemMetaObject.forObject(new FamilyDO());

        handler.updateFill(metaObject);

        assertEquals("sys", metaObject.getValue("modifier"),
                "新建实体没带该列时必须补值，否则无条件生成的 SET modifier = null 违反 NOT NULL");
    }

    @Test
    void handlerSkipsProjectionsThatHaveNoAuditColumns() {
        OperatorContextHolder.set(OPERATOR_ID);
        InspectionSampleDO sample = new InspectionSampleDO();
        sample.setSubject("family_photo");
        MetaObject metaObject = SystemMetaObject.forObject(sample);

        handler.insertFill(metaObject);
        handler.updateFill(metaObject);

        assertFalse(metaObject.hasSetter("creator"), "投影形态没有审计列，填充器应跳过而不是抛异常");
        assertEquals("family_photo", sample.getSubject(), "跳过不得破坏投影自身的数据");
    }
}
