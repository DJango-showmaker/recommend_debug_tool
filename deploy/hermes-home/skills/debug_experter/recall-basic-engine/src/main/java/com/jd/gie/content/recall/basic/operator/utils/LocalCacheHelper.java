package com.jd.gie.content.recall.basic.operator.utils;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.google.common.collect.HashBasedTable;

import java.util.concurrent.TimeUnit;

public class LocalCacheHelper {

    public static int MAXIMUMSIZE = 200000;

    private static final int LOCAL_VIDEO_MAX_SIZE = 100000;

    private static final int LOCAL_LIVE_MAX_SIZE = 100000;

    // @Value("${live.feature.cache.size}")
    private static final int LOCAL_SKU_MAX_SIZE = 400000;

    private static final int GUARANTEED_CONTENT_MAX_SIZE = (int) (1E5);

    private static final int VIDEO_STATUS_MAX_SIZE = (int) (1E5);

    private static final int USER_ACTION_SEQ_MAX_SIZE = (int) (1E5);

    private static final int GENERAL_LONG_EXPIRE_VALUE_MAX_SIZE = (int) (1E3);

    private static final int GENERAL_SHORT_EXPIRE_VALUE_MAX_SIZE = (int) (1E3);

    private static final int ITEM_PROPERTY_MAX_SIZE = (int) (5E2);

    /**
     * 视频维度：SKU列表，主SKU列表，产品词，视频三级类目
     */
    public static final Cache<String, Object> LOCAL_VIDEO_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(120, TimeUnit.MINUTES)
        .maximumSize(300000)
        .softValues()
        .build();

    /**
     * 直播间维度: SKU列表，主SKU列表，SKU列表对应三级类目，作者ID，直播状态
     */
    public static final Cache<String, Object> LOCAL_LIVE_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(1, TimeUnit.MINUTES)
        .maximumSize(LOCAL_LIVE_MAX_SIZE)
        .softValues()
        .build();

    /**
     * 基于sku分发的直播间维度的缓存:
     */
    public static final Cache<String, Object> LOCAL_SKU_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(1, TimeUnit.HOURS)
        .maximumSize(LOCAL_SKU_MAX_SIZE)
        .softValues()
        .build();

    /**
     * SKU缓存失败
     */
    public static final Cache<Long, Integer> LOCAL_SKU_FAILED_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(1, TimeUnit.HOURS)
        .maximumSize(LOCAL_SKU_MAX_SIZE)
        .softValues()
        .build();

    /**
     * 保量缓存
     */
    public static final Cache<String, Object> GUARANTEED_CONTENT_QUANTILE_SCORE_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(2, TimeUnit.MINUTES)
        .maximumSize(GUARANTEED_CONTENT_MAX_SIZE)
        .softValues()
        .build();

    /**
     * 视频状态缓存
     */
    public static final Cache<String, Object> VIDEO_STATUS_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(4, TimeUnit.HOURS)
        .maximumSize(10)
        .softValues()
        .build();

    /**
     * 10分钟缓存
     */
    public static final Cache<String, HashBasedTable<Integer, Integer, Object>> LOCAL_SKU_FUTURE_CACHE_10_MINUTES = Caffeine
        .newBuilder()
        .expireAfterWrite(10, TimeUnit.MINUTES)
        .maximumSize(MAXIMUMSIZE * 2)
        .softValues()
        .build();

    /**
     * 视频2分钟缓存
     */
    public static final Cache<String, HashBasedTable<Integer, Integer, Object>> LIVE_ITEM_CACHE_2_MINUTES = Caffeine
        .newBuilder()
        .expireAfterWrite(2, TimeUnit.MINUTES)
        .maximumSize(MAXIMUMSIZE * 2)
        .softValues()
        .build();

    /**
     * 视频10分钟缓存
     */
    public static final Cache<String, HashBasedTable<Integer, Integer, Object>> VIDEO_ITEM_CACHE_10_MINUTES = Caffeine
        .newBuilder()
        .expireAfterWrite(10, TimeUnit.MINUTES)
        .maximumSize(MAXIMUMSIZE * 2L)
        .softValues()
        .build();

    /**
     * 用户行为缓存
     */
    public static final Cache<String, Object> USER_ACTION_SEQ_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(1, TimeUnit.MINUTES)
        .maximumSize(USER_ACTION_SEQ_MAX_SIZE)
        .softValues()
        .build();

    /**
     * 通用长时间过期缓存
     */
    public static final Cache<String, Object> GENERAL_LONG_EXPIRE_VALUE_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(5, TimeUnit.MINUTES)
        .maximumSize(GENERAL_LONG_EXPIRE_VALUE_MAX_SIZE)
        .softValues()
        .build();

    /**
     * 通用短期过期缓存
     */
    public static final Cache<String, Object> GENERAL_SHORT_EXPIRE_VALUE_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(15, TimeUnit.SECONDS)
        .maximumSize(GENERAL_SHORT_EXPIRE_VALUE_MAX_SIZE)
        .softValues()
        .build();

    /**
     * 直播实时变化打分缓存
     */
    public static final Cache<String, Object> LIVE_REALTIME_SCORE_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(30, TimeUnit.SECONDS)
        .maximumSize(VIDEO_STATUS_MAX_SIZE)
        .softValues()
        .build();

    /**
     * 视频相关特征缓存
     */
    public static final Cache<String, Object> ITEM_PROPERTY_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(10, TimeUnit.MINUTES)
        .maximumSize(ITEM_PROPERTY_MAX_SIZE)
        .softValues()
        .build();

    /**
     * 作者属性缓存 - 6小时过期
     */
    public static final Cache<String, String> AUTHOR_ATTR_CACHE = Caffeine.newBuilder()
        .expireAfterWrite(6, TimeUnit.HOURS)
        .maximumSize(10000)
        .softValues()
        .build();

}
