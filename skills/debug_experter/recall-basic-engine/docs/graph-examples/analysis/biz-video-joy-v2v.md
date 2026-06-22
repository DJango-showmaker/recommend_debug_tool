# biz-video-joy-v2v

- 样本文件：`../full-config/biz-video-joy-v2v.response.json`
- 纯图文件：`../graphs/biz-video-joy-v2v.graph.json`
- 图版本：`1.0.0`
- 节点数：13
- 阶段分布：adapter=1, context/filter=7, merge=1, recall=3, trigger=1
- optionKind：DUCC=10, PATH_SELECTOR_EXPRESSION=3

## 关键物料

- 数据源：`dataSource/jimDb[30702]`, `dataSource/jimDb[cluster24928]`, `featureService/USER_FEATURE`
- DUCC key：`biz-video-joy-v2v-adaptor-config`, `biz-video-joy-v2v-trigger-config`, `biz-video-joy-v2v-user-click-fetch-config`, `biz-video-joy-v2v_merge_config`, `biz-video-wr-graph-v2v-trigger-config`, `biz-video-wr_cate_graph_v2v-trigger-config`, `context_param_expo_config`, `filters_ROMA_down_page_expo_config`, `filters_video_with_joy_server_expo_config`, `video_negative_feedback_config`
- 过滤维度：`content`
- matchName：`biz-video-joy-v2v`, `joy_v2v_graphsage`, `joy_v2v_icf_v2`

## 条件边

| 消费节点 | 输入 | 条件信号 |
| --- | --- | --- |
| merge | video-joy-v2v_recall | joy_v2v_icf_condition |
| merge | video-wr-graph-v2v_recall | joy_v2v_graphsage_condition |
| merge | joy_v2v_icf_v2_recall | joy_v2v_icf_v2_condition |

## 节点表

| # | id | op | 阶段 | depends | emits | optionKind | duccKey |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | requestProcessor | RequestAnalysisProcessor | context/filter | request:request | process_ctx | DUCC | context_param_expo_config |
| 2 | filters_ROMA_down_page_expo | CommonExposureJimDBFetchProcessor | context/filter | process_ctx | filters_ROMA_down_page_expo | DUCC | filters_ROMA_down_page_expo_config |
| 3 | filters_video_with_joy_server_expo | CommonExposureJimDBFetchProcessor | context/filter | process_ctx | filters_video_with_joy_server_expo | DUCC | filters_video_with_joy_server_expo_config |
| 4 | video_negative_feedback | VideoNegativeFeedbackRecallProcessor | context/filter | process_ctx | video_negative_feedback | DUCC | video_negative_feedback_config |
| 5 | userBehaviorsFetch | UserVideoBehaviorsFetchProcessor | trigger | filters_ROMA_down_page_expo<br>filters_video_with_joy_server_expo<br>video_negative_feedback | user_video_behavior_all_trigger | DUCC | biz-video-joy-v2v-user-click-fetch-config |
| 6 | joy_v2v_icf_condition | CommonConditionProcessor | context/filter | process_ctx | joy_v2v_icf_condition | PATH_SELECTOR_EXPRESSION |  |
| 7 | video-joy-v2v_recall | KKVScanProcessor | recall | user_video_behavior_all_trigger | video-joy-v2v_recall | DUCC | biz-video-joy-v2v-trigger-config |
| 8 | joy_v2v_graphsage_condition | CommonConditionProcessor | context/filter | process_ctx | joy_v2v_graphsage_condition | PATH_SELECTOR_EXPRESSION |  |
| 9 | video-wr-graph-v2v_recall | KKVScanProcessor | recall | user_video_behavior_all_trigger | video-wr-graph-v2v_recall | DUCC | biz-video-wr-graph-v2v-trigger-config |
| 10 | joy_v2v_icf_v2_condition | CommonConditionProcessor | context/filter | process_ctx | joy_v2v_icf_v2_condition | PATH_SELECTOR_EXPRESSION |  |
| 11 | joy_v2v_icf_v2_recall | KKVScanProcessor | recall | user_video_behavior_all_trigger | joy_v2v_icf_v2_recall | DUCC | biz-video-wr_cate_graph_v2v-trigger-config |
| 12 | merge | BasicRecallCommonPriorityMergeProcessor | merge | video-joy-v2v_recall [on joy_v2v_icf_condition]<br>video-wr-graph-v2v_recall [on joy_v2v_graphsage_condition]<br>joy_v2v_icf_v2_recall [on joy_v2v_icf_v2_condition] | merge_result | DUCC | biz-video-joy-v2v_merge_config |
| 13 | adaptor | RecallResultAdapterProcessor | adapter | merge_result | basic_recall_result | DUCC | biz-video-joy-v2v-adaptor-config |
