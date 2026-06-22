# biz-navi_sku_product_world

- 样本文件：`../full-config/navi_sku_product_world.response.json`
- 纯图文件：`../graphs/navi_sku_product_world.graph.json`
- 图版本：`1.0.0`
- 节点数：10
- 阶段分布：adapter=1, context/filter=6, merge=1, recall=1, trigger=1
- optionKind：DUCC=6, INLINE=4

## 关键物料

- 数据源：`dataSource/jimDb[cluster24928]`, `dataSource/jimDb[cluster29941]`, `featureService/USER_FEATURE`
- DUCC key：`filters_ROAM_down_page_expo`, `filters_ROAM_navi_fake_expo_config`, `filters_ROAM_realshow_expo_config`, `navi_title_v2_sku_adaptor_config`, `navi_title_v2_sku_merge-config`, `video_negative_feedback_config`
- 过滤维度：`content`
- matchName：`navi_x2v_product_world_to_video`

## 节点表

| # | id | op | 阶段 | depends | emits | optionKind | duccKey |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | requestProcessor | RequestAnalysisProcessor | context/filter | request:request | process_ctx | INLINE |  |
| 2 | filters_ROAM_down_page_expo | CommonExposureJimDBFetchProcessor | context/filter | process_ctx | filters_ROAM_down_page_expo | DUCC | filters_ROAM_down_page_expo |
| 3 | filters_ROAM_navi_fake_expo | CommonExposureJimDBFetchProcessor | context/filter | process_ctx | filters_ROAM_navi_fake_expo | DUCC | filters_ROAM_navi_fake_expo_config |
| 4 | chase_key_word_parse | BotbarParamParseProcessor | context/filter | process_ctx | chase_key_word_parse | INLINE |  |
| 5 | filters_ROAM_realshow_expo | CommonExposureJimDBFetchProcessor | context/filter | process_ctx | filters_ROAM_realshow_expo | DUCC | filters_ROAM_realshow_expo_config |
| 6 | video_negative_feedback | VideoNegativeFeedbackRecallProcessor | context/filter | process_ctx | video_negative_feedback | DUCC | video_negative_feedback_config |
| 7 | navi_sku_product_world_seed-trigger | TriggerFetchProcessor | trigger | process_ctx<br>video_negative_feedback<br>filters_ROAM_down_page_expo<br>filters_ROAM_realshow_expo<br>filters_ROAM_navi_fake_expo<br>chase_key_word_parse | navi_sku_product_world_seed-trigger | INLINE |  |
| 8 | navi_x2v_product_world_to_video | KKVScanProcessor | recall | navi_sku_product_world_seed-trigger | navi_x2v_product_world_to_video_item | INLINE |  |
| 9 | merge | BasicRecallCommonPriorityMergeProcessor | merge | navi_x2v_product_world_to_video_item | merge_result | DUCC | navi_title_v2_sku_merge-config |
| 10 | adaptor | RecallResultAdapterProcessor | adapter | merge_result | basic_recall_result | DUCC | navi_title_v2_sku_adaptor_config |
