package com.mouhin.family.tree.web.filter;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * 会话写闸门的运行指标：锁残留数量、最长剩余租约、冲突与残留次数。
 *
 * <p>正常写请求在响应提交后立刻释放锁，因此锁键数量应约等于并发写请求数、最长租约应是秒级。
 * 一旦最长租约逼近 30 分钟租约上限，说明有请求结束时没释放锁（v100 的泄漏形态），
 * 告警据此提前定位，而不是等用户看到「另一请求处理中」横幅才发现。</p>
 *
 * @author Family-Tree
 * @date 2026-12-01
 */
public class SessionWriteLockMetrics {

    private static final Logger logger = LoggerFactory.getLogger(SessionWriteLockMetrics.class);
    private static final String LOCK_KEY_PATTERN = "session:write:*";

    /** 单次 SCAN 的批大小，够用即可，过大反而占用 Redis 单线程 */
    private static final int SCAN_BATCH_SIZE = 100;

    /** 锁统计的缓存时长：抓取间隔为秒级，同一次抓取要读两个指标，避免重复扫描 */
    private static final long STAT_CACHE_TTL_MS = 5_000L;

    private final StringRedisTemplate redisTemplate;
    private final Counter conflictCounter;
    private final Counter retainedCounter;

    /** 索引 0 为锁键数量，索引 1 为最长剩余租约秒数 */
    private volatile long[] lockStats = new long[]{0L, 0L};
    private volatile long statsTimestamp;

    public SessionWriteLockMetrics(StringRedisTemplate redisTemplate, MeterRegistry meterRegistry) {
        this.redisTemplate = redisTemplate;
        this.conflictCounter = Counter.builder("ft.session.write.lock.conflicts")
                .description("会话写锁占用导致被拒绝的写请求次数")
                .register(meterRegistry);
        this.retainedCounter = Counter.builder("ft.session.write.lock.retained")
                .description("请求结束时未释放、只能等租约到期的会话写锁次数")
                .register(meterRegistry);
        Gauge.builder("ft.session.write.lock.keys", this, SessionWriteLockMetrics::lockKeyCount)
                .description("当前留存的会话写锁键数量")
                .register(meterRegistry);
        Gauge.builder("ft.session.write.lock.max.ttl.seconds", this, SessionWriteLockMetrics::lockMaxTtlSeconds)
                .description("留存会话写锁中最长的剩余租约秒数")
                .register(meterRegistry);
    }

    /** 记录一次因锁被占而返回 409 的写请求 */
    public void recordConflict() {
        conflictCounter.increment();
    }

    /**
     * 记录一次会话已换或已失效、只能由租约兜底回收的残留锁。
     *
     * <p>登录换发会话与登出本就会把旧锁留在租约内，所以该计数非零不是故障；
     * 持续增长并伴随最长租约逼近租约上限，才是释放判定失效的泄漏形态。</p>
     */
    public void recordRetainedLock() {
        retainedCounter.increment();
    }

    public double lockKeyCount() {
        return currentStats()[0];
    }

    public double lockMaxTtlSeconds() {
        return currentStats()[1];
    }

    private long[] currentStats() {
        long now = System.currentTimeMillis();
        if (now - statsTimestamp < STAT_CACHE_TTL_MS) {
            return lockStats;
        }
        long[] scanned = scanLockStats();
        lockStats = scanned;
        statsTimestamp = now;
        return scanned;
    }

    /**
     * 以 SCAN 遍历锁键统计数量与最长租约。
     *
     * <p>不用 KEYS：它与 Spring Session 的会话键共用一个实例，阻塞式全量遍历会拖慢同一 Redis
     * 上的登录与写请求。Redis 不可达时返回上次可用值以外的零值，指标缺失由抓取告警负责暴露。</p>
     *
     * @return 长度为 2 的数组，依次为锁键数量与最长剩余租约秒数
     */
    private long[] scanLockStats() {
        long keyCount = 0L;
        long maxTtl = 0L;
        ScanOptions options = ScanOptions.scanOptions().match(LOCK_KEY_PATTERN).count(SCAN_BATCH_SIZE).build();
        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                keyCount++;
                Long ttl = redisTemplate.getExpire(cursor.next(), TimeUnit.SECONDS);
                if (ttl != null && ttl > maxTtl) {
                    maxTtl = ttl;
                }
            }
        } catch (RuntimeException e) {
            logger.warn("Failed to scan session write lock stats", e);
        }
        return new long[]{keyCount, maxTtl};
    }
}
