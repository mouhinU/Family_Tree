package com.mouhin.family.tree.infrastructure.converter;

import com.mouhin.family.tree.domain.entity.CrossFamilyLink;
import com.mouhin.family.tree.domain.entity.CrossFamilyLinkProposal;
import com.mouhin.family.tree.domain.entity.CrossFamilyLinkProposalEvent;
import com.mouhin.family.tree.domain.entity.CrossFamilyLinkProposalVote;
import com.mouhin.family.tree.domain.entity.EventSignup;
import com.mouhin.family.tree.domain.entity.Family;
import com.mouhin.family.tree.domain.entity.FamilyAnniversary;
import com.mouhin.family.tree.domain.entity.FamilyEvent;
import com.mouhin.family.tree.domain.entity.FamilyGeneration;
import com.mouhin.family.tree.domain.entity.FamilyMember;
import com.mouhin.family.tree.domain.entity.FamilyMessage;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyOffering;
import com.mouhin.family.tree.domain.entity.FamilyPhoto;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.entity.FamilySetting;
import com.mouhin.family.tree.domain.entity.FamilySnapshot;
import com.mouhin.family.tree.domain.entity.FamilyUserNode;
import com.mouhin.family.tree.domain.entity.ForumReply;
import com.mouhin.family.tree.domain.entity.ForumTopic;
import com.mouhin.family.tree.domain.entity.MemorialMessage;
import com.mouhin.family.tree.domain.entity.Menu;
import com.mouhin.family.tree.domain.entity.NodeHistory;
import com.mouhin.family.tree.domain.entity.Notification;
import com.mouhin.family.tree.domain.entity.OperationLog;
import com.mouhin.family.tree.domain.entity.PhotoTag;
import com.mouhin.family.tree.domain.entity.PlatformSetting;
import com.mouhin.family.tree.domain.entity.PrivateMessage;
import com.mouhin.family.tree.domain.entity.RelationHistory;
import com.mouhin.family.tree.domain.entity.Role;
import com.mouhin.family.tree.domain.entity.RoleMenu;
import com.mouhin.family.tree.domain.entity.TimelineEvent;
import com.mouhin.family.tree.domain.entity.User;
import com.mouhin.family.tree.infrastructure.persistence.entity.EventSignupDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyAnniversaryDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyEventDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyGenerationDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyMemberDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyMessageDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyNodeLinkDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyNodeLinkProposalDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyNodeLinkProposalEventDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyNodeLinkProposalVoteDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyNodeDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyOfferingDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyPhotoDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyRelationDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilySettingDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilySnapshotDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyUserNodeDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.ForumReplyDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.ForumTopicDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.MemorialMessageDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.MenuDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.NodeHistoryDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.NotificationDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.OperationLogDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.PhotoTagDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.PlatformSettingDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.PrivateMessageDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.RelationHistoryDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.RoleDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.RoleMenuDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.SysUserDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.TimelineEventDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 层边界转换器的字段完整性回归（EX-20261202-001 的等价合规措施）。
 * <p>
 * 34 个手写转换器此前仅 7 个被间接覆盖，新增列漏改映射既不编译报错也不影响既有断言，
 * 正是该例外 {@code risk} 段所述「库里存了、领域对象读到 null」的静默数据丢失。
 * 本用例不逐字段手写断言，而是按类型给源对象灌入互不相同的非空值（库中按 0/1 承载的布尔列灌
 * 代表性值 1），要求 {@code toDomain} / {@code toDO} 之后同名字段（或登记的双侧别名）等值出现，
 * 使「漏映射」在 {@code ./mvnw verify} 阶段即可判定。
 * <p>
 * 口径边界：按字段名配对，只断言两侧都存在或有别名的字段；单侧独有的派生属性不在射程内。
 *
 * @author Family-Tree
 * @date 2026-12-05
 */
class ConverterRoundTripTest {

    /** 灌值基准：避开 0 / null，使失败信息可直接对位。 */
    private static final LocalDateTime BASE_DATE_TIME = LocalDateTime.of(2026, 3, 4, 5, 6, 7);
    private static final LocalDate BASE_DATE = BASE_DATE_TIME.toLocalDate();
    private static final BigDecimal BASE_DECIMAL = new BigDecimal("7.25");
    private static final String BASE_STRING = "ft-";
    private static final long BASE_LONG = 4000L;
    private static final int BASE_INTEGER = 300;

    /** 布尔列在库中的"真"值：转换器一律按 {@code == 1} 判定，故这类 Integer 字段只能灌 1。 */
    private static final int TRUE_FLAG_COLUMN_VALUE = 1;
    private static final int FALSE_FLAG_COLUMN_VALUE = 0;

    /** 矩阵中的映射组数：34 个转换器除 3 个投影 / 聚合形态外全部成对，提案转换器含 3 组。 */
    private static final int EXPECTED_PAIR_COUNT = 33;

    /** 矩阵去重后的成对转换器类数：34 − 3（{@code FamilyCount} / {@code UserCount} / {@code Inspection}）。 */
    private static final int EXPECTED_CONVERTER_COUNT = 31;

    private static final String METHOD_TO_DOMAIN = "toDomain";
    private static final String METHOD_TO_DO = "toDO";

    private static final List<ConversionPair> CONVERSION_PAIRS = List.of(
            new ConversionPair(CrossFamilyLinkConverter.class, CrossFamilyLink.class, FamilyNodeLinkDO.class),
            new ConversionPair(CrossFamilyLinkProposalConverter.class, CrossFamilyLinkProposal.class,
                    FamilyNodeLinkProposalDO.class),
            new ConversionPair(CrossFamilyLinkProposalConverter.class, CrossFamilyLinkProposalVote.class,
                    FamilyNodeLinkProposalVoteDO.class),
            new ConversionPair(CrossFamilyLinkProposalConverter.class, CrossFamilyLinkProposalEvent.class,
                    FamilyNodeLinkProposalEventDO.class),
            new ConversionPair(EventSignupConverter.class, EventSignup.class, EventSignupDO.class),
            new ConversionPair(FamilyConverter.class, Family.class, FamilyDO.class),
            new ConversionPair(FamilyAnniversaryConverter.class, FamilyAnniversary.class,
                    FamilyAnniversaryDO.class),
            new ConversionPair(FamilyEventConverter.class, FamilyEvent.class, FamilyEventDO.class),
            new ConversionPair(FamilyGenerationConverter.class, FamilyGeneration.class, FamilyGenerationDO.class),
            new ConversionPair(FamilyMemberConverter.class, FamilyMember.class, FamilyMemberDO.class),
            new ConversionPair(FamilyMessageConverter.class, FamilyMessage.class, FamilyMessageDO.class),
            new ConversionPair(FamilyNodeConverter.class, FamilyNode.class, FamilyNodeDO.class),
            new ConversionPair(FamilyOfferingConverter.class, FamilyOffering.class, FamilyOfferingDO.class),
            new ConversionPair(FamilyPhotoConverter.class, FamilyPhoto.class, FamilyPhotoDO.class),
            new ConversionPair(FamilyRelationConverter.class, FamilyRelation.class, FamilyRelationDO.class),
            new ConversionPair(FamilySettingConverter.class, FamilySetting.class, FamilySettingDO.class),
            new ConversionPair(FamilySnapshotConverter.class, FamilySnapshot.class, FamilySnapshotDO.class),
            new ConversionPair(FamilyUserNodeConverter.class, FamilyUserNode.class, FamilyUserNodeDO.class),
            new ConversionPair(ForumReplyConverter.class, ForumReply.class, ForumReplyDO.class),
            new ConversionPair(ForumTopicConverter.class, ForumTopic.class, ForumTopicDO.class),
            new ConversionPair(MemorialMessageConverter.class, MemorialMessage.class, MemorialMessageDO.class),
            new ConversionPair(MenuConverter.class, Menu.class, MenuDO.class),
            new ConversionPair(NodeHistoryConverter.class, NodeHistory.class, NodeHistoryDO.class),
            new ConversionPair(NotificationConverter.class, Notification.class, NotificationDO.class,
                    List.of("read", "readFlag")),
            new ConversionPair(OperationLogConverter.class, OperationLog.class, OperationLogDO.class),
            new ConversionPair(PhotoTagConverter.class, PhotoTag.class, PhotoTagDO.class),
            new ConversionPair(PlatformSettingConverter.class, PlatformSetting.class, PlatformSettingDO.class),
            new ConversionPair(PrivateMessageConverter.class, PrivateMessage.class, PrivateMessageDO.class,
                    List.of("read", "isRead")),
            new ConversionPair(RelationHistoryConverter.class, RelationHistory.class, RelationHistoryDO.class),
            new ConversionPair(RoleConverter.class, Role.class, RoleDO.class),
            new ConversionPair(RoleMenuConverter.class, RoleMenu.class, RoleMenuDO.class),
            new ConversionPair(TimelineEventConverter.class, TimelineEvent.class, TimelineEventDO.class),
            new ConversionPair(UserConverter.class, User.class, SysUserDO.class));

    @Test
    void matrix_coversEveryPairedConverter() {
        assertEquals(EXPECTED_PAIR_COUNT, CONVERSION_PAIRS.size(),
                "矩阵组数与基线不符：新增成对转换器须补入矩阵并同步本基线");
        long distinctConverters = CONVERSION_PAIRS.stream()
                .map(pair -> pair.converter().getSimpleName())
                .distinct()
                .count();
        assertEquals(EXPECTED_CONVERTER_COUNT, distinctConverters,
                "矩阵覆盖的转换器类数应与「34 个 − 3 个非成对形态」相符");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pairs")
    void toDomain_carriesEveryMappedColumn(ConversionPair pair) throws Exception {
        Object dataObject = newInstance(pair.doClass());
        Map<String, Object> written = fillFields(pair, pair.entityClass(), dataObject);

        Object entity = invokeConverter(pair, METHOD_TO_DOMAIN, pair.doClass(), dataObject);
        assertNotNull(entity, pair.label() + " 的 " + METHOD_TO_DOMAIN + " 返回 null");
        assertCarriedFields(pair, entity, written, METHOD_TO_DOMAIN);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pairs")
    void toDO_carriesEveryMappedColumn(ConversionPair pair) throws Exception {
        Object entity = newInstance(pair.entityClass());
        Map<String, Object> written = fillFields(pair, pair.doClass(), entity);

        Object dataObject = invokeConverter(pair, METHOD_TO_DO, pair.entityClass(), entity);
        assertNotNull(dataObject, pair.label() + " 的 " + METHOD_TO_DO + " 返回 null");
        assertCarriedFields(pair, dataObject, written, METHOD_TO_DO);
    }

    private static Stream<ConversionPair> pairs() {
        return CONVERSION_PAIRS.stream();
    }

    private void assertCarriedFields(ConversionPair pair, Object target,
                                     Map<String, Object> written, String methodName) {
        List<String> droppedFields = new ArrayList<>();
        List<String> alteredFields = new ArrayList<>();
        for (Map.Entry<String, Object> entry : written.entrySet()) {
            String targetName = pair.locateTargetField(target.getClass(), entry.getKey());
            if (targetName == null) {
                continue;
            }
            Object actual = readField(target, targetName);
            Object expected = coerce(entry.getValue(), field(target.getClass(), targetName).getType());
            if (actual == null) {
                droppedFields.add(targetName + " <- " + entry.getKey());
            } else if (!Objects.equals(expected, actual)) {
                alteredFields.add(targetName + ": 期望 " + expected + " 实际 " + actual);
            }
        }
        assertEquals(List.of(), droppedFields, pair.label() + "." + methodName + " 未映射这些字段");
        assertEquals(List.of(), alteredFields, pair.label() + "." + methodName + " 改写了字段值");
    }

    private Object invokeConverter(ConversionPair pair, String methodName,
                                   Class<?> parameterType, Object argument) throws Exception {
        Method method = pair.converter().getMethod(methodName, parameterType);
        return method.invoke(null, argument);
    }

    /** 双侧同名但类型不同时（菜单与私信的三个 0/1 列），按库列语义折算期望值。 */
    private Object coerce(Object value, Class<?> targetType) {
        if (value instanceof Boolean flag && targetType == Integer.class) {
            return Integer.valueOf(Boolean.TRUE.equals(flag) ? TRUE_FLAG_COLUMN_VALUE : FALSE_FLAG_COLUMN_VALUE);
        }
        if (value instanceof Integer number && targetType == Boolean.class) {
            return Boolean.valueOf(number.intValue() == TRUE_FLAG_COLUMN_VALUE);
        }
        return value;
    }

    private Map<String, Object> fillFields(ConversionPair pair, Class<?> targetClass, Object source) {
        Map<String, Object> written = new LinkedHashMap<>();
        int ordinal = 0;
        for (Field declared : source.getClass().getDeclaredFields()) {
            if (isSkipped(declared)) {
                continue;
            }
            boolean booleanColumn = isBooleanColumn(pair, targetClass, declared);
            Object value = sampleValue(declared.getType(), ordinal, booleanColumn);
            assertNotNull(value, "未支持的字段类型: " + source.getClass().getSimpleName()
                    + "." + declared.getName() + " -> " + declared.getType().getSimpleName());
            setField(declared, source, value);
            written.put(declared.getName(), value);
            ordinal++;
        }
        return written;
    }

    /** 该源字段在目标侧是否以布尔形态承载（决定 Integer 字段灌代表性 0/1 还是序号值）。 */
    private boolean isBooleanColumn(ConversionPair pair, Class<?> targetClass, Field declared) {
        if (declared.getType() != Integer.class) {
            return false;
        }
        String targetName = pair.locateTargetField(targetClass, declared.getName());
        return targetName != null && field(targetClass, targetName).getType() == Boolean.class;
    }

    private Object sampleValue(Class<?> type, int ordinal, boolean booleanColumn) {
        if (type == Long.class) {
            return Long.valueOf(BASE_LONG + ordinal);
        }
        if (type == Integer.class) {
            return booleanColumn ? Integer.valueOf(TRUE_FLAG_COLUMN_VALUE) : Integer.valueOf(BASE_INTEGER + ordinal);
        }
        if (type == String.class) {
            return BASE_STRING + ordinal;
        }
        if (type == Boolean.class) {
            return Boolean.TRUE;
        }
        if (type == LocalDateTime.class) {
            return BASE_DATE_TIME.plusDays(ordinal);
        }
        if (type == LocalDate.class) {
            return BASE_DATE.plusDays(ordinal);
        }
        if (type == BigDecimal.class) {
            return BASE_DECIMAL.add(BigDecimal.valueOf(ordinal));
        }
        return null;
    }

    private Object readField(Object target, String name) {
        Field declared = field(target.getClass(), name);
        declared.setAccessible(true);
        try {
            return declared.get(target);
        } catch (IllegalAccessException e) {
            throw new AssertionError(target.getClass().getSimpleName() + "." + name + " 不可读", e);
        }
    }

    private void setField(Field declared, Object target, Object value) {
        declared.setAccessible(true);
        try {
            declared.set(target, value);
        } catch (IllegalAccessException e) {
            throw new AssertionError(target.getClass().getSimpleName() + "." + declared.getName() + " 不可写", e);
        }
    }

    private Field field(Class<?> owner, String name) {
        try {
            return owner.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            throw new AssertionError(owner.getSimpleName() + " 无字段 " + name, e);
        }
    }

    private boolean isSkipped(Field declared) {
        return Modifier.isStatic(declared.getModifiers()) || Modifier.isFinal(declared.getModifiers())
                || declared.isSynthetic();
    }

    private Object newInstance(Class<?> type) throws Exception {
        return type.getDeclaredConstructor().newInstance();
    }

    /**
     * 一组 DO ⇄ 领域实体映射。
     *
     * @param converter 转换器类
     * @param entityClass 领域实体类
     * @param doClass 持久化 DO 类
     * @param aliases 双侧改名字段（领域字段名, DO 字段名），无改名时为空
     */
    private record ConversionPair(Class<?> converter, Class<?> entityClass, Class<?> doClass, List<String> aliases) {

        private static final List<String> NO_ALIAS = List.of();

        ConversionPair(Class<?> converter, Class<?> entityClass, Class<?> doClass) {
            this(converter, entityClass, doClass, NO_ALIAS);
        }

        String label() {
            return converter.getSimpleName() + ":" + doClass.getSimpleName();
        }

        /** 源字段在目标侧的名字：优先同名，其次登记别名，均无则返回 null 表示不参与断言。 */
        String locateTargetField(Class<?> targetClass, String sourceName) {
            if (hasField(targetClass, sourceName)) {
                return sourceName;
            }
            if (aliases.size() != 2 || !aliases.contains(sourceName)) {
                // 不含该判断时，任何未同名匹配的字段都会被强配到 aliases.get(0)（DO 新增 creator/modifier 即中招）
                return null;
            }
            String counterpart = sourceName.equals(aliases.get(0)) ? aliases.get(1) : aliases.get(0);
            return hasField(targetClass, counterpart) ? counterpart : null;
        }

        private static boolean hasField(Class<?> targetClass, String name) {
            try {
                targetClass.getDeclaredField(name);
                return true;
            } catch (NoSuchFieldException e) {
                return false;
            }
        }
    }
}
