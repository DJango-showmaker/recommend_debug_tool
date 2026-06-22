# biz-video-boost

- 样本文件：`../full-config/biz-video-boost.response.json`
- 纯图文件：`../graphs/biz-video-boost.graph.json`
- 图版本：`1.0.0`
- 节点数：9
- 阶段分布：adapter=1, context/filter=3, enrich/transform=1, merge=1, recall=2, trigger=1
- optionKind：DUCC=7, INLINE=1, PATH_SELECTOR_EXPRESSION=1

## 关键物料

- 数据源：`dataSource/ES[videoBoostES]`, `dataSource/jimDb[cluster24928]`, `featureService/UADS_ITEM_CLIENT`, `featureService/USER_FEATURE`
- DUCC key：`filters_ROMA_down_page_expo_config`, `user_video_behavior_all_trigger_config_new`, `video_boost_es_random_recall_config`, `video_boost_es_tag_recall_config`, `video_boost_merge_config`, `video_boost_v1_adaptor_config`, `video_feature_config`
- 过滤维度：`content`
- matchName：`videoBoostRandom`, `videoBoostTag`

## 条件边

| 消费节点 | 输入 | 条件信号 |
| --- | --- | --- |
| merge | video_es_tag_recall | tag_condition |

## 节点表

| # | id | op | 阶段 | depends | emits | optionKind | duccKey |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | requestProcessor | RequestAnalysisProcessor | context/filter | request:request | process_ctx | INLINE |  |
| 2 | filters_ROMA_down_page_expo | CommonExposureJimDBFetchProcessor | context/filter | process_ctx | filters_ROMA_down_page_expo | DUCC | filters_ROMA_down_page_expo_config |
| 3 | userBehaviorsFetch | UserVideoBehaviorsFetchProcessor | trigger | process_ctx | user_video_behavior_all_trigger | DUCC | user_video_behavior_all_trigger_config_new |
| 4 | videoFeatureFetch | VideoFeatureFetchProcessor | enrich/transform | user_video_behavior_all_trigger | video_trigger_tag | DUCC | video_feature_config |
| 5 | video_es_random_recall | VideoBoostESRecallProcessor | recall | filters_ROMA_down_page_expo | video_es_random_recall | DUCC | video_boost_es_random_recall_config |
| 6 | tag_condition | CommonConditionProcessor | context/filter | process_ctx | tag_condition | PATH_SELECTOR_EXPRESSION |  |
| 7 | video_es_tag_recall | VideoCommonEsRecallProcessor | recall | filters_ROMA_down_page_expo<br>video_trigger_tag | video_es_tag_recall | DUCC | video_boost_es_tag_recall_config |
| 8 | merge | BasicRecallCommonPriorityMergeProcessor | merge | video_es_random_recall<br>video_es_tag_recall [on tag_condition] | merge_result | DUCC | video_boost_merge_config |
| 9 | adaptor | RecallResultAdapterProcessor | adapter | merge_result | basic_recall_result | DUCC | video_boost_v1_adaptor_config |
