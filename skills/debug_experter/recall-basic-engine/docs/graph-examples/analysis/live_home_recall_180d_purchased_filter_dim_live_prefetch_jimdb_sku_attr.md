# biz-live_home_recall_180d_purchased_filter_dim_live_prefetch_jimdb_sku_attr

- 样本文件：`../full-config/live_home_recall_180d_purchased_filter_dim_live_prefetch_jimdb_sku_attr.response.json`
- 纯图文件：`../graphs/live_home_recall_180d_purchased_filter_dim_live_prefetch_jimdb_sku_attr.graph.json`
- 图版本：`1.0.0`
- 节点数：20
- 阶段分布：adapter=1, context/filter=3, enrich/transform=3, merge=1, recall=10, trigger=2
- optionKind：DUCC=19, UNSPECIFIED=1

## 关键物料

- 数据源：`dataSource/jimDb[cluster23452]`, `dataSource/jimDb[cluster23653]`, `dataSource/jimDb[cluster24683]`, `dataSource/jimDb[cluster25296]`, `dataSource/jimDb[cluster29791]`
- DUCC key：`author2live_config`, `author2liveboost_config`, `author_live_recall_config`, `author_style_boost_live_recall_config`, `author_type_bi_live_recall_config`, `author_type_bi_trigger_config`, `biauthor2live_config`, `context_param_expo_config`, `homepage_expo_config`, `hot_live_recall_config`, `hotlist_recall_config`, `mainpage_v1_adaptor_config`, `mainpage_v1_merge_content_config`, `prefetch_sku_jimdb_attr_config`, `sku_repurchase_filter_config`, `tranHotLiveToSku_config`, `tranRecallHotLiveToSku_config`, `ub_author_seed_v2_trigger_config`
- 过滤维度：`sku`
- matchName：`author2live`, `author2liveboost`, `biauthor2live`, `hot_live`, `tranHotLiveToSku`, `tranRecallHotLiveToSku`

## 节点表

| # | id | op | 阶段 | depends | emits | optionKind | duccKey |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | requestProcessor | RequestAnalysisProcessor | context/filter | request:request | request_parser | DUCC | context_param_expo_config |
| 2 | homepage_expo | ContentExposureJimDBFetchProcessor | context/filter | request_parser | exposure_ctx | DUCC | homepage_expo_config |
| 3 | sku_repurchase_filter | CommonExposureJimDBFetchProcessor | context/filter | exposure_ctx | process_ctx | DUCC | sku_repurchase_filter_config |
| 4 | author_style_boost_live_recall | KVScanProcessor | recall | process_ctx | author_style_boost_live_recall | DUCC | author_style_boost_live_recall_config |
| 5 | author2liveboost | ContentExpandAttrRecallProcessor | recall | author_style_boost_live_recall | author2liveboost | DUCC | author2liveboost_config |
| 6 | author_type_bi_trigger | TriggerFetchProcessor | trigger | process_ctx | author_type_bi_trigger | DUCC | author_type_bi_trigger_config |
| 7 | author_type_bi_live_recall | KKVScanProcessor | recall | author_type_bi_trigger | author_type_bi_live_recall | DUCC | author_type_bi_live_recall_config |
| 8 | biauthor2live | ContentExpandAttrRecallProcessor | recall | author_type_bi_live_recall | biauthor2live | DUCC | biauthor2live_config |
| 9 | ub_author_seed_v2_trigger | TriggerFetchProcessor | trigger | process_ctx | ub_author_seed_v2_trigger | DUCC | ub_author_seed_v2_trigger_config |
| 10 | author_live_recall | KKVScanProcessor | recall | ub_author_seed_v2_trigger | author_live_recall | DUCC | author_live_recall_config |
| 11 | author2live | ContentExpandAttrRecallProcessor | recall | author_live_recall | author2live | DUCC | author2live_config |
| 12 | hotlist | KVScanProcessor | recall | process_ctx | hotlist_recall | DUCC | hotlist_recall_config |
| 13 | tranRecallHotLiveToSku | ContentExpandAttrRecallProcessor | recall | hotlist_recall | tranRecallHotLiveToSku | DUCC | tranRecallHotLiveToSku_config |
| 14 | hot_live | KVScanProcessor | recall | process_ctx | hot_live | DUCC | hot_live_recall_config |
| 15 | tranHotLiveToSku | ContentExpandAttrRecallProcessor | recall | hot_live | tranHotLiveToSku | DUCC | tranHotLiveToSku_config |
| 16 | concat_multi_recalls | ConcatMultiRecallItemsProcessor | enrich/transform | author2liveboost<br>biauthor2live<br>author2live<br>tranRecallHotLiveToSku<br>tranHotLiveToSku | concat_multi_recalls | DUCC | mainpage_v1_merge_content_config |
| 17 | prefetch_sku_attr | MultiSourceItemAttrProcessor | enrich/transform | concat_multi_recalls | prefetch_sku_attr | DUCC | prefetch_sku_jimdb_attr_config |
| 18 | fetch_item_attr_done | WithDependencyProcessor | enrich/transform | prefetch_sku_attr | fetch_item_attr_done_empty | UNSPECIFIED |  |
| 19 | merge | MainPageLiveSkuMergeProcessor | merge | fetch_item_attr_done_empty<br>author2liveboost<br>biauthor2live<br>author2live<br>tranRecallHotLiveToSku<br>tranHotLiveToSku | merge_result | DUCC | mainpage_v1_merge_content_config |
| 20 | adaptor | RecallResultAdapterProcessor | adapter | merge_result | basic_recall_result | DUCC | mainpage_v1_adaptor_config |
