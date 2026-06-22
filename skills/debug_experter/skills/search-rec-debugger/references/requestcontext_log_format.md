# requestContext 日志格式

## 查询参数

```json
{
  "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-requestContext",
  "size": 1
}
```

**requestKey 格式**: `{bizId}-{requestId}-requestContext`

## 返回结构

查询结果位于 `resultList[0]`，结构如下：

### 顶层字段 (8个)

| 字段 | 类型 | 说明 |
|------|------|------|
| app | string | 应用名称 |
| system | string | 系统名称 |
| requestContext | object | 请求上下文 |
| requestKey | string | 请求Key |
| requestId | string | 请求ID |
| env | string | 环境 |
| group | string | 分组 |
| timestamp | number | 时间戳 |

### requestContext 结构

| 字段 | 类型 | 说明 |
|------|------|------|
| sub_graph_monitor | object | 子图监控 |
| all_exp_params | object | 所有实验参数 |

### sub_graph_monitor 字段

包含约 19 个子图执行状态：

| 子图Key | 说明 |
|---------|------|
| subGraph.g_rerank_pile_mainpage_add | 重排子图 |
| subGraph.g_condition_benefit | 条件收益子图 |
| subGraph.g_rank_author_strategy | 排序主播策略子图 |
| subGraph.g_rank | 排序子图 |
| subGraph.g_post_rank | 后排序子图 |
| subGraph.g_recall_live | 直播召回子图 |
| subGraph.g_data_extract_disney | Disney数据提取子图 |
| subGraph.g_recall | 召回子图 |
| subGraph.g_data_extract_benefit | 收益数据提取子图 |
| subGraph.g_jimdb | JimDB子图 |
| subGraph.g_exposure_real | 真实曝光子图 |
| subGraph.g_recall_benefit | 收益召回子图 |
| subGraph.g_recall_emb | Embedding召回子图 |
| subGraph.g_exposure | 曝光子图 |
| subGraph.g_end | 结束子图 |
| subGraph.g_recall_sku | SKU召回子图 |
| subGraph.g_data_extract | 数据提取子图 |
| subGraph.g_recall_live_disney | Disney直播召回子图 |
| subGraph.g_crowd_tags | 人群标签子图 |

### all_exp_params 字段

实验参数映射，Key 为策略路径，Value 为参数值（字符串或JSON）。示例：
- `biz-40000006/g_rerank_pile_mainpage_add/GeneralItemLevelWeightAdjuster___hardworking/weightMap`
- `biz-40000006/g_rerank_pile_mainpage_add/ItemBiImageProcessor___base/zoomRatioThreshold`
- `biz-40000006/g_mixrank/SimpleMerge___base/bigcardCityBlackList`

### 示例

```json
{
  "hitCount": 1,
  "resultList": [{
    "app": "ai-merge-engine-live",
    "system": "ai-recall-engine",
    "requestContext": {
      "sub_graph_monitor": {
        "subGraph.g_rerank_pile_mainpage_add": {...},
        "subGraph.g_rank": {...},
        "subGraph.g_recall": {...}
      },
      "all_exp_params": {
        "HP": {
          "biz-40000006/g_rerank_pile_mainpage_add/GeneralItemLevelWeightAdjuster___hardworking/weightMap": "{...}"
        }
      }
    },
    "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-requestContext",
    "requestId": "25c94dcf-7e14-4d98-a268-9f3e8f13a303",
    "env": "prod",
    "group": "ai-merge-engine-live",
    "timestamp": 1780311413507
  }]
}
```
