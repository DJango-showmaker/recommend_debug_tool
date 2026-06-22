# biz-video-long-trigger

- 样本文件：`../full-config/biz-video-long-trigger.response.json`
- 纯图文件：`../graphs/biz-video-long-trigger.graph.json`
- 图版本：`1.0.0`
- 节点数：15
- 阶段分布：adapter=1, context/filter=7, enrich/transform=1, merge=1, recall=4, trigger=1
- optionKind：DUCC=8, INLINE=3, PATH_SELECTOR_EXPRESSION=4

## 关键物料

- 数据源：`dataSource/ES[contentRecES]`, `dataSource/jimDb[cluster24928]`, `featureService/UADS_ITEM_CLIENT`, `featureService/USER_FEATURE`
- DUCC key：`context_param_expo_config`, `filters_ROMA_down_page_expo_config`, `user_video_behavior_all_trigger_config_new`, `video_boost_merge_config`, `video_boost_v1_adaptor_config`, `video_es_author_recall_config`, `video_es_ip_recall_config`, `video_negative_feedback_config`
- 过滤维度：`content`
- matchName：`videoEsAuthor`, `videoEsCollection`, `videoEsIp`, `videoEsJhlFirstCategory`

## 条件边

| 消费节点 | 输入 | 条件信号 |
| --- | --- | --- |
| merge | video_es_brand_recall | brand_condition |
| merge | video_es_author_recall | author_condition |
| merge | video_es_collection_recall | collection_condition |
| merge | video_es_jhl_first_category_recall | jhl_first_category_condition |

## 节点表

| # | id | op | 阶段 | depends | emits | optionKind | duccKey |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | requestProcessor | RequestAnalysisProcessor | context/filter | request:request | process_ctx | DUCC | context_param_expo_config |
| 2 | video_negative_feedback | VideoNegativeFeedbackRecallProcessor | context/filter | process_ctx | video_negative_feedback | DUCC | video_negative_feedback_config |
| 3 | userBehaviorsFetch | UserVideoBehaviorsFetchProcessor | trigger | process_ctx | user_video_behavior_all_trigger | DUCC | user_video_behavior_all_trigger_config_new |
| 4 | filters_ROMA_down_page_expo | CommonExposureJimDBFetchProcessor | context/filter | video_negative_feedback | filters_ROMA_down_page_expo | DUCC | filters_ROMA_down_page_expo_config |
| 5 | videoFeatureFetch | VideoFeatureFetchProcessor | enrich/transform | user_video_behavior_all_trigger | video_trigger_tag<br>video_trigger_brand<br>video_trigger_author<br>video_trigger_cid1 | INLINE |  |
| 6 | video_es_brand_recall | VideoCommonEsRecallProcessor | recall | filters_ROMA_down_page_expo<br>video_trigger_brand | video_es_brand_recall | DUCC | video_es_ip_recall_config |
| 7 | video_es_author_recall | VideoCommonEsRecallProcessor | recall | filters_ROMA_down_page_expo<br>video_trigger_author | video_es_author_recall | DUCC | video_es_author_recall_config |
| 8 | video_es_collection_recall | VideoCommonEsRecallProcessor | recall | filters_ROMA_down_page_expo<br>video_trigger_tag | video_es_collection_recall | INLINE |  |
| 9 | video_es_jhl_first_category_recall | VideoCommonEsRecallProcessor | recall | filters_ROMA_down_page_expo<br>video_trigger_cid1 | video_es_jhl_first_category_recall | INLINE |  |
| 10 | brand_condition | CommonConditionProcessor | context/filter | process_ctx | brand_condition | PATH_SELECTOR_EXPRESSION |  |
| 11 | author_condition | CommonConditionProcessor | context/filter | process_ctx | author_condition | PATH_SELECTOR_EXPRESSION |  |
| 12 | collection_condition | CommonConditionProcessor | context/filter | process_ctx | collection_condition | PATH_SELECTOR_EXPRESSION |  |
| 13 | jhl_first_category_condition | CommonConditionProcessor | context/filter | process_ctx | jhl_first_category_condition | PATH_SELECTOR_EXPRESSION |  |
| 14 | merge | BasicRecallCommonPriorityMergeProcessor | merge | video_es_brand_recall [on brand_condition]<br>video_es_author_recall [on author_condition]<br>video_es_collection_recall [on collection_condition]<br>video_es_jhl_first_category_recall [on jhl_first_category_condition] | merge_result | DUCC | video_boost_merge_config |
| 15 | adaptor | RecallResultAdapterProcessor | adapter | merge_result | basic_recall_result | DUCC | video_boost_v1_adaptor_config |
