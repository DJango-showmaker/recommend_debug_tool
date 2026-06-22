# 日志格式文档索引

## 日志类型总览

推荐链路日志分为 4 层，共 9 种格式文档：

### 1. 接入层

| 文档 | 说明 |
|------|------|
| [cas_log_format.md](./cas_log_format.md) | 接入服务日志（content_access_service） |
| [cas_log_pre_state_values.md](./cas_log_pre_state_values.md) | casLog pre_state 值类型 |

### 2. 算法层

| 文档 | 说明 |
|------|------|
| [algotrace_log_format.md](./algotrace_log_format.md) | 算法 Trace 日志（请求级摘要） |
| [algodebug_log_format.md](./algodebug_log_format.md) | 算法 Debug 日志（详细调试） |

### 3. 召回层

| 文档 | 说明 |
|------|------|
| [recall_log_format.md](./recall_log_format.md) | 召回层日志（recall-basic-engine） |

### 4. 详情日志（通过 requestKey 查询）

| 文档 | 说明 |
|------|------|
| [rerankerdetail_log_format.md](./rerankerdetail_log_format.md) | 重排详情日志 |
| [userprofile_log_format.md](./userprofile_log_format.md) | 用户画像日志 |
| [postrankresult_log_format.md](./postrankresult_log_format.md) | 后排序结果日志 |
| [requestcontext_log_format.md](./requestcontext_log_format.md) | 请求上下文日志 |
| [stage_logs_format.md](./stage_logs_format.md) | 阶段结果日志（stageResultInfo） |

## 快速查询指南

### 通过 requestId 查询
- 接入层: `casLog` → `{"requestId": "xxx", "size": 100}`
- 算法 Trace: `algoTraceLog` → `{"requestId": "xxx", "bizId": "xxx", "size": 1}`
- 算法 Debug: `algoDebugLog` → `{"requestId": "xxx", "size": 10000}`
- 召回层: `recallLog` → `{"requestId": "xxx"}`

### 通过 requestKey 查询（详情日志）
格式: `{bizId}-{requestId}-{type}`

| type | 查询示例 |
|------|----------|
| reRankerDetail | `{"requestKey": "40000006-xxx-reRankerDetail", "size": 1}` |
| userProfile | `{"requestKey": "40000006-xxx-userProfile", "size": 1}` |
| postRankResult | `{"requestKey": "40000006-xxx-postRankResult", "size": 1}` |
| requestContext | `{"requestKey": "40000006-xxx-requestContext", "size": 1}` |
| stageScoreInfo | `{"requestKey": "40000006-xxx-stageScoreInfo", "size": 1}` |
| stageSkuInfo | `{"requestKey": "40000006-xxx-stageSkuInfo", "size": 1}` |

### 通过 traceId 查询
- 算法 Debug: `algoDebugLog` → `{"traceId": "xxx", "size": 10000}`

## 关键字段说明

| 字段 | 说明 |
|------|------|
| requestId | 请求ID，接入层、算法层、召回层共用 |
| trace_id | Trace ID，用于串联全链路日志（不同于 requestId） |
| bizId | 业务场景ID，大接口 = 40000006 |
| pin | 用户ID |

## 其他参考文档

| 文档 | 说明 |
|------|------|
| [detail_logs_index.md](./detail_logs_index.md) | 详情日志查询索引 |
| [bizid_notes.md](./bizid_notes.md) | bizId 映射备注 |
| [api_reference.md](./api_reference.md) | DataCenter HTTP 接口参考 |
| [es_mapping.md](./es_mapping.md) | ES 日志 mapping 说明 |
| [architecture.md](./architecture.md) | 系统架构说明 |
