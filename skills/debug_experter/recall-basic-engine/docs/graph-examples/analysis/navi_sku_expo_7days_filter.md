# biz-navi_sku_expo_7days_filter

- 样本文件：`../full-config/navi_sku_expo_7days_filter.response.json`
- 纯图文件：`../graphs/navi_sku_expo_7days_filter.graph.json`
- 图版本：`1.0.0`
- 节点数：29
- 阶段分布：adapter=1, context/filter=6, enrich/transform=2, merge=1, recall=9, trigger=10
- optionKind：DUCC=17, INLINE=12

## 关键物料

- 数据源：`dataSource/jimDb[cluster23452]`, `dataSource/jimDb[cluster24928]`, `dataSource/jimDb[cluster27131]`, `dataSource/jimDb[cluster29941]`, `featureService/USER_FEATURE`
- DUCC key：`bottomguide_authorid2v_offline-config`, `bottomguide_authorid2v_offline_joy-config`, `bottomguide_video_luckymoney_recall-config`, `celebrity-fans-seed-trigger-config`, `comment-celebrity-seed-video-trigger-config`, `filters_ROAM_down_page_expo`, `filters_ROAM_navi_fake_expo_config`, `filters_ROAM_realshow_expo_config`, `follow-anchor-celebrity-seed-video-trigger-config`, `high_homepage_ctr_sku_seed-trigger-config`, `like-celebrity-seed-video-trigger-config`, `navi_common_adaptor_config`, `navi_filter_user_history_7_days_expo`, `navi_top_query_sku_for_not_click_users_seed-config`, `prefer_cid3_seed-trigger-config`, `share-celebrity-seed-video-trigger-config`, `video_negative_feedback_config`
- 过滤维度：`content`, `sku`
- matchName：`bottomguide_authorid2v_offline`, `bottomguide_authorid2v_offline_joy`, `bottomguide_default_recall_data_joy`, `bottomguide_video_ctr_recall_realtime_joy`, `bottomguide_video_luckymoney_recall`, `national_subsidy_hot_video`, `national_subsidy_sku2v`, `navi_prefer_cid3_to_video`, `navi_sku_to_video`

## 节点表

| # | id | op | 阶段 | depends | emits | optionKind | duccKey |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | requestProcessor | RequestAnalysisProcessor | context/filter | request:request | process_ctx | INLINE |  |
| 2 | filters_ROMA_down_page_expo | CommonExposureJimDBFetchProcessor | context/filter | process_ctx | filters_ROMA_down_page_expo | DUCC | filters_ROAM_down_page_expo |
| 3 | navi_filter_user_history_7_days_expo | CommonExposureJimDBFetchProcessor | context/filter | process_ctx | navi_filter_user_history_7_days_expo | DUCC | navi_filter_user_history_7_days_expo |
| 4 | filters_ROAM_navi_fake_expo | CommonExposureJimDBFetchProcessor | context/filter | process_ctx | filters_ROAM_navi_fake_expo | DUCC | filters_ROAM_navi_fake_expo_config |
| 5 | filters_ROAM_realshow_expo | CommonExposureJimDBFetchProcessor | context/filter | process_ctx | filters_ROAM_realshow_expo | DUCC | filters_ROAM_realshow_expo_config |
| 6 | video_negative_feedback | VideoNegativeFeedbackRecallProcessor | context/filter | process_ctx | video_negative_feedback | DUCC | video_negative_feedback_config |
| 7 | follow_anchor-celebrity-seed-video-trigger | TriggerFetchProcessor | trigger | process_ctx | follow_anchor-celebrity-seed-video-trigger | DUCC | follow-anchor-celebrity-seed-video-trigger-config |
| 8 | share-celebrity-seed-video-trigger | TriggerFetchProcessor | trigger | process_ctx<br>video_negative_feedback<br>filters_ROMA_down_page_expo<br>filters_ROAM_realshow_expo<br>filters_ROAM_navi_fake_expo<br>navi_filter_user_history_7_days_expo | share-celebrity-seed-video-trigger | DUCC | share-celebrity-seed-video-trigger-config |
| 9 | like-celebrity-seed-video-trigger | TriggerFetchProcessor | trigger | process_ctx | like-celebrity-seed-video-trigger | DUCC | like-celebrity-seed-video-trigger-config |
| 10 | celebrity-fans-seed-trigger | TriggerFetchProcessor | trigger | process_ctx | celebrity-fans-seed-trigger | DUCC | celebrity-fans-seed-trigger-config |
| 11 | comment-celebrity-seed-video-trigger | TriggerFetchProcessor | trigger | process_ctx | comment-celebrity-seed-video-trigger | DUCC | comment-celebrity-seed-video-trigger-config |
| 12 | celebrity-seed-merge | ConcatMultiTriggersProcessor | trigger | follow_anchor-celebrity-seed-video-trigger<br>share-celebrity-seed-video-trigger<br>like-celebrity-seed-video-trigger<br>celebrity-fans-seed-trigger<br>comment-celebrity-seed-video-trigger | celebrity-seed-trigger | INLINE |  |
| 13 | navi_top_query_sku_for_not_click_users_seed-trigger | TriggerFetchProcessor | trigger | process_ctx | navi_top_query_sku_for_not_click_users_seed-trigger | DUCC | navi_top_query_sku_for_not_click_users_seed-config |
| 14 | high_homepage_ctr_sku_seed-trigger | TriggerFetchProcessor | trigger | process_ctx<br>video_negative_feedback<br>filters_ROMA_down_page_expo<br>filters_ROAM_realshow_expo<br>filters_ROAM_navi_fake_expo<br>navi_filter_user_history_7_days_expo | high_homepage_ctr_sku_seed-trigger | DUCC | high_homepage_ctr_sku_seed-trigger-config |
| 15 | sku-seed-merge | ConcatMultiTriggersProcessor | trigger | high_homepage_ctr_sku_seed-trigger<br>navi_top_query_sku_for_not_click_users_seed-trigger | sku-seed-trigger | INLINE |  |
| 16 | prefer_cid3_seed-trigger | TriggerFetchProcessor | trigger | process_ctx<br>video_negative_feedback<br>filters_ROMA_down_page_expo<br>filters_ROAM_realshow_expo<br>filters_ROAM_navi_fake_expo<br>navi_filter_user_history_7_days_expo | prefer_cid3_seed-trigger | DUCC | prefer_cid3_seed-trigger-config |
| 17 | navi_sku_to_video | KKVScanProcessor | recall | sku-seed-trigger | navi_sku_to_video_item | INLINE |  |
| 18 | national_subsidy_sku2v | KKVScanProcessor | recall | sku-seed-trigger | national_subsidy_sku2v_item | INLINE |  |
| 19 | national_subsidy_hot_video | KVScanProcessor | recall | process_ctx<br>video_negative_feedback<br>filters_ROMA_down_page_expo<br>filters_ROAM_realshow_expo<br>filters_ROAM_navi_fake_expo<br>navi_filter_user_history_7_days_expo | national_subsidy_hot_video_item | INLINE |  |
| 20 | navi_prefer_cid3_to_video | KKVScanProcessor | recall | prefer_cid3_seed-trigger | navi_prefer_cid3_to_video_item | INLINE |  |
| 21 | bottomguide_authorid2v_offline | KKVScanProcessor | recall | celebrity-seed-trigger | bottomguide_authorid2v_offline_item | DUCC | bottomguide_authorid2v_offline-config |
| 22 | bottomguide_authorid2v_offline_joy | KKVScanProcessor | recall | celebrity-seed-trigger | bottomguide_authorid2v_offline_joy_item | DUCC | bottomguide_authorid2v_offline_joy-config |
| 23 | bottomguide_default_recall_data_joy | KVScanProcessor | recall | process_ctx<br>video_negative_feedback<br>filters_ROMA_down_page_expo<br>filters_ROAM_realshow_expo<br>filters_ROAM_navi_fake_expo | bottomguide_default_recall_data_joy_item | INLINE |  |
| 24 | bottomguide_video_ctr_recall_realtime_joy | KVScanProcessor | recall | process_ctx<br>video_negative_feedback<br>filters_ROMA_down_page_expo<br>filters_ROAM_realshow_expo<br>filters_ROAM_navi_fake_expo | bottomguide_video_ctr_recall_realtime_joy_item | INLINE |  |
| 25 | bottomguide_video_luckymoney_recall | ActivityCoinLayerProcessor | recall | process_ctx<br>video_negative_feedback<br>filters_ROAM_navi_fake_expo<br>filters_ROAM_realshow_expo<br>filters_ROMA_down_page_expo | bottomguide_video_luckymoney_recall_item | DUCC | bottomguide_video_luckymoney_recall-config |
| 26 | merge | BasicRecallCommonPriorityMergeProcessor | merge | bottomguide_video_luckymoney_recall_item<br>bottomguide_video_ctr_recall_realtime_joy_item<br>national_subsidy_sku2v_item<br>bottomguide_default_recall_data_joy_item<br>national_subsidy_hot_video_item<br>bottomguide_authorid2v_offline_item<br>bottomguide_authorid2v_offline_joy_item<br>navi_sku_to_video_item<br>navi_prefer_cid3_to_video_item | merge_result_raw | INLINE |  |
| 27 | prefetch_sku_text_info | MultiSourceItemAttrProcessor | enrich/transform | merge_result_raw | prefetch_sku_text_info | INLINE |  |
| 28 | prefetch_sku_icon_info | MultiSourceItemAttrProcessor | enrich/transform | prefetch_sku_text_info | merge_result | INLINE |  |
| 29 | adaptor | RecallResultAdapterProcessor | adapter | merge_result | basic_recall_result | DUCC | navi_common_adaptor_config |
