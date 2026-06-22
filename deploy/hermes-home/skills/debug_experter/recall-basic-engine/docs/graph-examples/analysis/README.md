# 线上召回图样本分析

本目录由 `scripts/analyze-graph-examples.py` 从 `../full-config/*.response.json` 生成。
full-config 样本已经递归脱敏，敏感键的值会替换为 `__REDACTED__`。

## 样本总览

| 图 | 节点数 | 阶段分布 | optionKind | 条件边 |
| --- | --- | --- | --- | --- |
| [biz-live_home_disney_recall_v0](biz-live_home_disney_recall_v0.md) | 15 | adapter=1, context/filter=2, enrich/transform=3, merge=1, recall=8 | DUCC=14, UNSPECIFIED=1 | 0 |
| [biz-video-boost](biz-video-boost.md) | 9 | adapter=1, context/filter=3, enrich/transform=1, merge=1, recall=2, trigger=1 | DUCC=7, INLINE=1, PATH_SELECTOR_EXPRESSION=1 | 1 |
| [biz-video-goods-v2v](biz-video-goods-v2v.md) | 13 | adapter=1, context/filter=7, merge=1, recall=3, trigger=1 | DUCC=10, PATH_SELECTOR_EXPRESSION=3 | 3 |
| [biz-video-joy-v2v](biz-video-joy-v2v.md) | 13 | adapter=1, context/filter=7, merge=1, recall=3, trigger=1 | DUCC=10, PATH_SELECTOR_EXPRESSION=3 | 3 |
| [biz-video-long-trigger](biz-video-long-trigger.md) | 15 | adapter=1, context/filter=7, enrich/transform=1, merge=1, recall=4, trigger=1 | DUCC=8, INLINE=3, PATH_SELECTOR_EXPRESSION=4 | 4 |
| [biz-live_home_recall_180d_purchased_filter_dim_live_prefetch_jimdb_sku_attr](live_home_recall_180d_purchased_filter_dim_live_prefetch_jimdb_sku_attr.md) | 20 | adapter=1, context/filter=3, enrich/transform=3, merge=1, recall=10, trigger=2 | DUCC=19, UNSPECIFIED=1 | 0 |
| [biz-navi_sku_expo_7days_filter](navi_sku_expo_7days_filter.md) | 29 | adapter=1, context/filter=6, enrich/transform=2, merge=1, recall=9, trigger=10 | DUCC=17, INLINE=12 | 0 |
| [biz-navi_sku_product_world](navi_sku_product_world.md) | 10 | adapter=1, context/filter=6, merge=1, recall=1, trigger=1 | DUCC=6, INLINE=4 | 0 |

## 总体统计

- 样本数：8
- 节点总数：124
- 阶段总分布：adapter=8, context/filter=41, enrich/transform=10, merge=8, recall=40, trigger=17

## Processor 出现次数

| Processor | 次数 |
| --- | --- |
| CommonExposureJimDBFetchProcessor | 14 |
| KKVScanProcessor | 14 |
| CommonConditionProcessor | 11 |
| TriggerFetchProcessor | 11 |
| KVScanProcessor | 10 |
| ContentExpandAttrRecallProcessor | 9 |
| RecallResultAdapterProcessor | 8 |
| RequestAnalysisProcessor | 8 |
| BasicRecallCommonPriorityMergeProcessor | 6 |
| VideoCommonEsRecallProcessor | 5 |
| VideoNegativeFeedbackRecallProcessor | 5 |
| MultiSourceItemAttrProcessor | 4 |
| UserVideoBehaviorsFetchProcessor | 4 |
| ConcatMultiRecallItemsProcessor | 2 |
| ConcatMultiTriggersProcessor | 2 |
| ContentExposureJimDBFetchProcessor | 2 |
| MainPageLiveSkuMergeProcessor | 2 |
| VideoFeatureFetchProcessor | 2 |
| WithDependencyProcessor | 2 |
| ActivityCoinLayerProcessor | 1 |
| BotbarParamParseProcessor | 1 |
| VideoBoostESRecallProcessor | 1 |
