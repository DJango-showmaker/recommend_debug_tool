# 详情日志查询指南

## 概述

Trace 日志分为两类：

1. **请求 Trace Log**：使用 `requestId` 查询，返回请求级别的摘要信息
2. **详情日志**：使用 `requestKey` 查询，返回详细的中间结果

## requestKey 格式

```
{bizId}-{requestId}-{type}
```

## 日志查询接口（4种）

| 接口 | 服务层 | 文档 |
|------|--------|------|
| `/casLog` | 接入层 | [cas_log_format.md](./cas_log_format.md) |
| `/algoTraceLog` | merger 算法层 | [algotrace_log_format.md](./algotrace_log_format.md) |
| `/algoDebugLog` | merger 调试日志 | [algodebug_log_format.md](./algodebug_log_format.md) |
| `/recallLog` | recall 召回层 | [recall_log_format.md](./recall_log_format.md) |

## 详情日志（6种，通过 algoTraceLog + requestKey 查询）

| type | 说明 | 文档 |
|------|------|------|
| `reRankerDetail` | 重排详情 | [rerankerdetail_log_format.md](./rerankerdetail_log_format.md) |
| `userProfile` | 用户画像 | [userprofile_log_format.md](./userprofile_log_format.md) |
| `postRankResult` | 后排序结果 | [postrankresult_log_format.md](./postrankresult_log_format.md) |
| `requestContext` | 请求上下文 | [requestcontext_log_format.md](./requestcontext_log_format.md) |
| `stageScoreInfo` | 阶段分数信息 | [stage_logs_format.md](./stage_logs_format.md) |
| `stageSkuInfo` | 阶段SKU信息 | [stage_logs_format.md](./stage_logs_format.md) |

**注意**：`stageScoreInfo` 和 `stageSkuInfo` 合并后称为 `stageResultInfo`，需分别查询后合并。

## 查询示例

```bash
# 查询 reRankerDetail
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{"requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-reRankerDetail", "size": 1}'

# 查询 userProfile
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{"requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-userProfile", "size": 1}'

# 查询 requestContext
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{"requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-requestContext", "size": 1}'

# 查询 postRankResult
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{"requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-postRankResult", "size": 1}'

# 查询 stageScoreInfo
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{"requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-stageScoreInfo", "size": 1}'

# 查询 stageSkuInfo
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{"requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-stageSkuInfo", "size": 1}'
```

## 各详情返回结构速查

| 详情类型 | 主字段 |
|----------|--------|
| reRankerDetail | `reRankerDetail.propertyDetail` (itemId, score), `reRankerDetail.policyDetail` (6个策略数组) |
| userProfile | `userFeatureMap` (约20个用户特征) |
| postRankResult | `postRankerPolicyDetail.policyDetail` (5个策略数组) |
| requestContext | `requestContext.sub_graph_monitor` (19个子图), `requestContext.all_exp_params` |
| stageResultInfo | 25个字段数组（9个分数 + 16个SKU） |
