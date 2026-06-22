package com.jd.gie.content.recall.basic.operator.utils;

import com.googlecode.aviator.AviatorEvaluator;
import com.googlecode.aviator.Expression;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/**
 * AviatorEvaluator 工具类 提供表达式缓存机制，避免重复编译导致的元空间增加问题
 *
 * @author AI Assistant
 */
@Slf4j
public class AviatorEvaluatorUtil {

    /**
     * 表达式缓存项，包含Expression和访问计数
     */
    private static class CacheEntry {

        private final Expression expression;

        private final AtomicLong accessCount;

        private final AtomicLong lastAccessTime;

        public CacheEntry(Expression expression) {
            this.expression = expression;
            this.accessCount = new AtomicLong(1);
            this.lastAccessTime = new AtomicLong(System.currentTimeMillis());
        }

        public Expression getExpression() {
            return expression;
        }

        public long getAccessCount() {
            return accessCount.get();
        }

        public long getLastAccessTime() {
            return lastAccessTime.get();
        }

        public void incrementAccess() {
            this.accessCount.incrementAndGet();
            this.lastAccessTime.set(System.currentTimeMillis());
        }

    }

    /**
     * 表达式缓存，key为表达式字符串，value为CacheEntry对象
     */
    private static final Map<String, CacheEntry> EXPRESSION_CACHE = new ConcurrentHashMap<>();

    /**
     * 缓存大小限制，防止内存泄漏
     */
    private static final int MAX_CACHE_SIZE = 1000;

    /**
     * 全局访问计数器，用于统计
     */
    private static final AtomicLong globalAccessCounter = new AtomicLong(0L);

    /**
     * 缓存清理锁
     */
    private static final ReentrantLock CACHE_CLEAN_LOCK = new ReentrantLock();

    /**
     * 执行表达式，带缓存机制
     * @param expression 表达式字符串
     * @param env 环境变量Map
     * @return 执行结果
     */
    public static Object execute(String expression, Map<String, Object> env) {
        if (StringUtils.isBlank(expression)) {
            log.warn("Expression is blank, returning null");
            return null;
        }

        try {
            Expression compiledExpression = getCompiledExpression(expression);
            return compiledExpression.execute(env);
        }
        catch (Exception e) {
            log.warn("Failed to execute expression: {}", expression, e);
            throw new RuntimeException("Expression execution failed", e);
        }
    }

    /**
     * 获取编译后的表达式，优先从缓存获取
     * @param expression 表达式字符串
     * @return 编译后的Expression对象
     */
    private static Expression getCompiledExpression(String expression) {
        // 先从缓存获取
        CacheEntry cacheEntry = EXPRESSION_CACHE.get(expression);

        if (cacheEntry != null) {
            // 更新访问计数
            cacheEntry.incrementAccess();
            globalAccessCounter.incrementAndGet();
            return cacheEntry.getExpression();
        }

        // 缓存未命中，编译表达式
        synchronized (AviatorEvaluatorUtil.class) {
            // 双重检查
            cacheEntry = EXPRESSION_CACHE.get(expression);
            if (cacheEntry != null) {
                cacheEntry.incrementAccess();
                globalAccessCounter.incrementAndGet();
                return cacheEntry.getExpression();
            }

            // 检查缓存大小，必要时清理
            if (EXPRESSION_CACHE.size() >= MAX_CACHE_SIZE) {
                cleanCache();
            }

            // 编译新表达式
            Expression compiledExpression = AviatorEvaluator.compile(expression);
            CacheEntry newEntry = new CacheEntry(compiledExpression);
            EXPRESSION_CACHE.put(expression, newEntry);
            globalAccessCounter.incrementAndGet();

            log.debug("Compiled and cached new expression: {}, cache size: {}", expression, EXPRESSION_CACHE.size());

            return compiledExpression;
        }
    }

    /**
     * 清理缓存，移除最少使用的表达式
     */
    private static void cleanCache() {
        if (!CACHE_CLEAN_LOCK.tryLock()) {
            return; // 如果有其他线程在清理，直接返回
        }

        try {
            if (EXPRESSION_CACHE.size() < MAX_CACHE_SIZE) {
                return; // 再次检查，可能已经被其他线程清理了
            }

            // 找出访问次数最少的表达式进行清理
            int removeCount = MAX_CACHE_SIZE / 4; // 清理25%的缓存
            EXPRESSION_CACHE.entrySet().stream().sorted((e1, e2) -> {
                // 优先按访问次数排序，次数相同则按最后访问时间排序
                int countCompare = Long.compare(e1.getValue().getAccessCount(), e2.getValue().getAccessCount());
                if (countCompare != 0) {
                    return countCompare;
                }
                return Long.compare(e1.getValue().getLastAccessTime(), e2.getValue().getLastAccessTime());
            }).limit(removeCount).forEach(entry -> {
                String key = entry.getKey();
                EXPRESSION_CACHE.remove(key);
            });

            log.info("Cleaned expression cache, removed {} entries, current size: {}", removeCount,
                    EXPRESSION_CACHE.size());

        }
        finally {
            CACHE_CLEAN_LOCK.unlock();
        }
    }

    /**
     * 清空所有缓存
     */
    public static void clearCache() {
        synchronized (AviatorEvaluatorUtil.class) {
            EXPRESSION_CACHE.clear();
            globalAccessCounter.set(0L);
            log.info("Cleared all expression cache");
        }
    }

    /**
     * 获取缓存统计信息
     * @return 缓存统计信息
     */
    public static CacheStats getCacheStats() {
        return new CacheStats(EXPRESSION_CACHE.size(), MAX_CACHE_SIZE, globalAccessCounter.get());
    }

    /**
     * 缓存统计信息
     */
    public static class CacheStats {

        private final int cacheSize;

        private final int maxCacheSize;

        private final long totalAccess;

        public CacheStats(int cacheSize, int maxCacheSize, long totalAccess) {
            this.cacheSize = cacheSize;
            this.maxCacheSize = maxCacheSize;
            this.totalAccess = totalAccess;
        }

        public int getCacheSize() {
            return cacheSize;
        }

        public int getMaxCacheSize() {
            return maxCacheSize;
        }

        public long getTotalAccess() {
            return totalAccess;
        }

        @Override
        public String toString() {
            return String.format("CacheStats{cacheSize=%d, maxCacheSize=%d, totalAccess=%d}", cacheSize, maxCacheSize,
                    totalAccess);
        }

    }

}