package com.mouhin.family.tree.application.listener;

import com.mouhin.family.tree.domain.event.FamilyCreatedEvent;
import com.mouhin.family.tree.domain.event.MemberJoinedEvent;
import com.mouhin.family.tree.domain.event.NodeCreatedEvent;
import com.mouhin.family.tree.domain.repository.FamilyMemberRepository;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.lang.reflect.Method;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 家族统计事件监听器单元测试：校验缓存刷新口径与事务传播注解。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@ExtendWith(MockitoExtension.class)
class FamilyStatisticsEventListenerTest {

    private static final Long FAMILY_ID = 100L;
    private static final Long OPERATOR_ID = 1L;
    private static final Long NODE_ID = 40L;
    private static final String MEMBER_KEY = "family:stats:member:100";
    private static final String NODE_KEY = "family:stats:node:100";
    private static final Duration CACHE_TTL = Duration.ofMinutes(60);

    @Mock
    private FamilyMemberRepository familyMemberRepository;

    @Mock
    private FamilyNodeRepository familyNodeRepository;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private SimpleMeterRegistry meterRegistry;
    private FamilyStatisticsEventListener listener;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        listener = new FamilyStatisticsEventListener(familyMemberRepository, familyNodeRepository,
                meterRegistry, stringRedisTemplate);
    }

    @Test
    void handleMemberJoined_refreshesCacheAndCounter() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(familyMemberRepository.countByFamilyId(FAMILY_ID)).thenReturn(5L);

        listener.handleMemberJoined(MemberJoinedEvent.of(FAMILY_ID, OPERATOR_ID, "testUser"));

        verify(valueOperations).set(MEMBER_KEY, "5", CACHE_TTL);
        assertEquals(1.0, meterRegistry.get("family.member.join").counter().count());
    }

    @Test
    void handleNodeCreated_refreshesCacheAndCounter() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(familyNodeRepository.countByFamilyId(FAMILY_ID)).thenReturn(12L);

        listener.handleNodeCreated(NodeCreatedEvent.of(FAMILY_ID, NODE_ID, "张大爷", OPERATOR_ID,
                "testUser", "127.0.0.1"));

        verify(valueOperations).set(NODE_KEY, "12", CACHE_TTL);
        assertEquals(1.0, meterRegistry.get("family.node.create").counter().count());
    }

    @Test
    void handleFamilyCreated_initializesBothCaches() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

        listener.handleFamilyCreated(FamilyCreatedEvent.of(FAMILY_ID, OPERATOR_ID, "蒙氏家族"));

        verify(valueOperations).set(MEMBER_KEY, "1", CACHE_TTL);
        verify(valueOperations).set(NODE_KEY, "0", CACHE_TTL);
    }

    @Test
    void handleMemberJoined_cacheFailure_doesNotPropagate() {
        when(familyMemberRepository.countByFamilyId(FAMILY_ID)).thenReturn(5L);
        when(stringRedisTemplate.opsForValue()).thenThrow(new IllegalStateException("redis down"));

        assertDoesNotThrow(() -> listener.handleMemberJoined(MemberJoinedEvent.of(FAMILY_ID, OPERATOR_ID, "testUser")));
        assertEquals(0.0, meterRegistry.get("family.member.join").counter().count());
    }

    @Test
    void getMemberCount_cacheHit_skipsRepository() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(MEMBER_KEY)).thenReturn("9");

        assertEquals(9L, listener.getMemberCount(FAMILY_ID));
        verifyNoInteractions(familyMemberRepository);
    }

    @Test
    void getMemberCount_cacheMiss_loadsAndBackfills() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(MEMBER_KEY)).thenReturn(null);
        when(familyMemberRepository.countByFamilyId(FAMILY_ID)).thenReturn(7L);

        assertEquals(7L, listener.getMemberCount(FAMILY_ID));
        verify(valueOperations).set(MEMBER_KEY, "7", CACHE_TTL);
    }

    @Test
    void getNodeCount_cacheMiss_loadsAndBackfills() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(NODE_KEY)).thenReturn(null);
        when(familyNodeRepository.countByFamilyId(FAMILY_ID)).thenReturn(11L);

        assertEquals(11L, listener.getNodeCount(FAMILY_ID));
        verify(valueOperations).set(NODE_KEY, "11", CACHE_TTL);
    }

    @Test
    void statisticsHandlersDeclareAfterCommitPhase() throws NoSuchMethodException {
        assertAfterCommit("handleMemberJoined", MemberJoinedEvent.class);
        assertAfterCommit("handleNodeCreated", NodeCreatedEvent.class);
        assertAfterCommit("handleFamilyCreated", FamilyCreatedEvent.class);
    }

    private void assertAfterCommit(String methodName, Class<?> eventType) throws NoSuchMethodException {
        Method method = FamilyStatisticsEventListener.class.getDeclaredMethod(methodName, eventType);
        assertNull(method.getAnnotation(EventListener.class),
                methodName + " must not stay a bare @EventListener (未提交即写缓存)");
        TransactionalEventListener annotation = method.getAnnotation(TransactionalEventListener.class);
        assertNotNull(annotation, methodName + " must carry @TransactionalEventListener");
        assertEquals(TransactionPhase.AFTER_COMMIT, annotation.phase(),
                methodName + " must run after the publisher commits");
    }
}
