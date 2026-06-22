# biz-live_home_disney_recall_v0

- 样本文件：`../full-config/biz-live_home_disney_recall_v0.response.json`
- 纯图文件：`../graphs/biz-live_home_disney_recall_v0.graph.json`
- 图版本：`1.0.0`
- 节点数：15
- 阶段分布：adapter=1, context/filter=2, enrich/transform=3, merge=1, recall=8
- optionKind：DUCC=14, UNSPECIFIED=1

## 关键物料

- 数据源：`dataSource/jimDb[cluster23653]`, `dataSource/jimDb[cluster24683]`, `dataSource/jimDb[cluster27956]`
- DUCC key：`context_param_expo_config`, `homepage_expo_config`, `mainpage_disney_recall_config_lf`, `mainpage_disney_recall_config_lw`, `mainpage_disney_recall_config_rf`, `mainpage_disney_recall_config_rw`, `mainpage_v1_adaptor_config`, `mainpage_v1_merge_content_config`, `prefetch_sku_jimdb_attr_config`, `recall_hot_live_sku_config_disney`
- 过滤维度：无
- matchName：`disneyRecall`

## 节点表

| # | id | op | 阶段 | depends | emits | optionKind | duccKey |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | requestProcessor | RequestAnalysisProcessor | context/filter | request:request | request_parser | DUCC | context_param_expo_config |
| 2 | homepage_expo | ContentExposureJimDBFetchProcessor | context/filter | request_parser | exposure_ctx | DUCC | homepage_expo_config |
| 3 | disney_live_lf | KVScanProcessor | recall | exposure_ctx | disney_live_lf | DUCC | mainpage_disney_recall_config_lf |
| 4 | tranHotLiveToSku_lf | ContentExpandAttrRecallProcessor | recall | disney_live_lf | tranHotLiveToSku_lf | DUCC | recall_hot_live_sku_config_disney |
| 5 | disney_live_rf | KVScanProcessor | recall | exposure_ctx | disney_live_rf | DUCC | mainpage_disney_recall_config_rf |
| 6 | tranHotLiveToSku_rf | ContentExpandAttrRecallProcessor | recall | disney_live_rf | tranHotLiveToSku_rf | DUCC | recall_hot_live_sku_config_disney |
| 7 | disney_live_lw | KVScanProcessor | recall | exposure_ctx | disney_live_lw | DUCC | mainpage_disney_recall_config_lw |
| 8 | tranHotLiveToSku_lw | ContentExpandAttrRecallProcessor | recall | disney_live_lw | tranHotLiveToSku_lw | DUCC | recall_hot_live_sku_config_disney |
| 9 | disney_live_rw | KVScanProcessor | recall | exposure_ctx | disney_live_rw | DUCC | mainpage_disney_recall_config_rw |
| 10 | tranHotLiveToSku_rw | ContentExpandAttrRecallProcessor | recall | disney_live_rw | tranHotLiveToSku_rw | DUCC | recall_hot_live_sku_config_disney |
| 11 | concat_multi_recalls | ConcatMultiRecallItemsProcessor | enrich/transform | tranHotLiveToSku_lf<br>tranHotLiveToSku_rf<br>tranHotLiveToSku_lw<br>tranHotLiveToSku_rw | concat_multi_recalls | DUCC | mainpage_v1_merge_content_config |
| 12 | prefetch_sku_attr | MultiSourceItemAttrProcessor | enrich/transform | concat_multi_recalls | prefetch_sku_attr | DUCC | prefetch_sku_jimdb_attr_config |
| 13 | fetch_item_attr_done | WithDependencyProcessor | enrich/transform | prefetch_sku_attr | fetch_item_attr_done_empty | UNSPECIFIED |  |
| 14 | merge | MainPageLiveSkuMergeProcessor | merge | fetch_item_attr_done_empty<br>tranHotLiveToSku_lf<br>tranHotLiveToSku_rf<br>tranHotLiveToSku_lw<br>tranHotLiveToSku_rw | merge_result | DUCC | mainpage_v1_merge_content_config |
| 15 | adaptor | RecallResultAdapterProcessor | adapter | merge_result | basic_recall_result | DUCC | mainpage_v1_adaptor_config |
