package com.mouhin.family.tree.infrastructure.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.mouhin.family.tree.common.util.OperatorContextHolder;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

/**
 * 审计列 {@code creator} / {@code modifier} 的操作人填充器。
 * <p>
 * V48 为 34 张存量表补了这两列但无写入方，现值由数据库默认值 {@code sys} 填充、不代表真实操作人
 * （AGENTS.md C1「无操作人真源」条与本批订正、ADR-008）。本类把该真源接上：取值唯一来源是
 * {@link OperatorContextHolder}，即 web 层从会话读到的登录账号 ID。
 * <p>
 * <b>两个 MyBatis-Plus 机制前提决定了本类的写法</b>（见 {@code docs/known-version-pitfalls.md} 第 7 节）：
 * 一是 {@code TableInfo.isWithInsertFill()} / {@code isWithUpdateFill()} 为假时根本不会回调本类，故 DO 的
 * 审计列必须带 {@code fill}（{@code creator = INSERT}、{@code modifier = INSERT_UPDATE}）；二是带 {@code fill}
 * 的列在 {@code TableFieldInfo} 里<b>跳过判空</b>、无条件进 INSERT 列表与 UPDATE 的 SET 子句，
 * 而这两列是 {@code NOT NULL}——所以未绑定操作人时也必须写出 {@code sys}，否则该列被显式写成 NULL 直接违反约束。
 * <p>
 * 更新路径的取舍：无登录态（定时任务、WebSocket 线程、未登录请求）时<b>不改写</b> {@code modifier}，
 * 只在实体本身没带该列值时用 {@code sys} 兜住 NOT NULL。因此 {@code modifier} 的语义是
 * "最后一次由登录用户触发的写"，而非"最后一次写"——后者会让系统作业把某个人名继续挂在自己名下。
 * <p>
 * {@code update(null, wrapper)} 不携带实体，MyBatis-Plus 不会调用 {@code updateFill}，这类更新点不会刷新
 * {@code modifier}（全仓该形态的调用点计数见 ADR-008）；全仓无自定义 {@code @Insert}，故插入路径全覆盖。
 *
 * @author Family-Tree
 * @date 2026-12-09
 */
@Component
public class AuditFieldMetaObjectHandler implements MetaObjectHandler {

    /**
     * 审计列在 DO 侧的属性名（列名同名，见 V48 迁移）
     */
    private static final String CREATOR_FIELD = "creator";

    /**
     * 最后修改人属性名
     */
    private static final String MODIFIER_FIELD = "modifier";

    /**
     * 无操作人上下文时写入的占位值，与该两列的数据库默认值一致（V48 出厂值）
     */
    private static final String SYSTEM_OPERATOR = "sys";

    @Override
    public void insertFill(MetaObject metaObject) {
        String operator = orSystem(OperatorContextHolder.currentOperator());
        fillWhenAbsent(metaObject, CREATOR_FIELD, operator);
        fillWhenAbsent(metaObject, MODIFIER_FIELD, operator);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        String operator = OperatorContextHolder.currentOperator();
        if (operator != null) {
            overwrite(metaObject, MODIFIER_FIELD, operator);
            return;
        }
        fillWhenAbsent(metaObject, MODIFIER_FIELD, SYSTEM_OPERATOR);
    }

    /**
     * 仅在 DO 声明了该属性且调用方未显式赋值时写入：投影形态的类没有这两个属性，回填用例可自带真值。
     */
    private void fillWhenAbsent(MetaObject metaObject, String fieldName, String operator) {
        if (!supports(metaObject, fieldName) || metaObject.getValue(fieldName) != null) {
            return;
        }
        metaObject.setValue(fieldName, operator);
    }

    /**
     * 更新即刷新：审计列的语义是"最后一次改这行的操作人"，调用方的旧值不得压过当前操作人。
     */
    private void overwrite(MetaObject metaObject, String fieldName, String operator) {
        if (!supports(metaObject, fieldName)) {
            return;
        }
        metaObject.setValue(fieldName, operator);
    }

    private boolean supports(MetaObject metaObject, String fieldName) {
        return metaObject.hasSetter(fieldName) && metaObject.hasGetter(fieldName);
    }

    private static String orSystem(String operator) {
        return operator == null ? SYSTEM_OPERATOR : operator;
    }
}
