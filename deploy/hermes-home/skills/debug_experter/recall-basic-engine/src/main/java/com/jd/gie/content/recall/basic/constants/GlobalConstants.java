package com.jd.gie.content.recall.basic.constants;

/**
 * @author wangyaolin1
 * @date 2025/1/17 16:33
 */
public class GlobalConstants {

    /**
     * 服务端曝光jimdbkey filter_{userUUID}_{bizId}_server_expo
     */
    public static final String exposure_cache_key_format = "filter_{0}_{1}_server_expo";

    public static final String CONTENT_MERGER_APPLICATION_NAME = "jdos_intelligence-merge-engine";

    /**
     * 服务端曝光 jimdb key filter_{userUUID}_{bizId}_server_expo
     */
    public static final String EXPOSURE_CACHE_KEY_FORMAT = "filter_{0}_{1}_server_expo";

    /**
     * 服务端 sku 曝光
     */
    public static final String SKU_EXPOSURE_CACHE_KEY_FORMAT = "filter_{0}_{1}_sku_server_expo";

    /**
     * 服务端 bitype 曝光
     */
    public static final String BITYPE_EXPOSURE_CACHE_KEY_FORMAT = "filter_{0}_{1}_bitype_server_expo";

    /**
     * 品牌词 jimdb key
     */
    public static final String BRAND_NAME_CACHE_KEY_FORMAT = "x2v_video-sku-brand_{0}_pair";

    /**
     * merger 记录的 sku 伪曝光数据
     */
    public static final String FAKE_EXPOSURE_SKU_TABLE_NAME = "__merger_sku_exposure";

    /**
     * merger 记录的 item 伪曝光数据
     */
    public static final String FAKE_EXPOSURE_ITEM_TABLE_NAME = "__merger_item_exposure";

    /**
     * 大接口透传信息
     */
    public static final String REFER_INFO = "refererInfo";

    /**
     * 大接口透传信息
     */
    public static final String DETAIL_SKU_ID = "detail_sku_id";

}
