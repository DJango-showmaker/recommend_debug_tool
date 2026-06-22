---
name: search-rec-trace
description: >
  通过requestId/itemId串联全链路日志(接入层→算法层→召回层)，定位问题阶段。
  支持查看各阶段详情日志(stageResult/重排/用户画像)。
  当用户提到全链路追踪、requestId查询、itemId定位、详情日志、stageResult时触发。
---

# 全链路追踪 + 详情日志

## 全链路

```
casLog(接入层) → algoTraceLog(merger层) → recallLog(召回层)
```

### 步骤1: casLog 接入层

```bash
curl .../casLog -d '{"pin":"{pin}","activity_id":"{BPC}","pre_state":"出入参","request_time":"{start}.000,{end}.999","size":100}'
```

展示: `request_time  pre_state  pin  activity_id  request_id  trace_id  business_line`

### 步骤2: algoTraceLog 算法层

```bash
curl .../algoTraceLog -d '{"requestId":"{requestId}","bizId":"{bizId}","size":10}'
```

时间过滤: `timestampStart`/`timestampEnd`（Long毫秒）

展示: `time  dataVersion  pin  bizId  requestId  cost  items(N): [id1, id2, ...]`

### 步骤3: recallLog 召回层

```bash
curl .../recallLog -d '{"requestId":"{requestId}","bizId":"{bizId}","pin":"{pin}"}'
```

### 定位结论

| 接入层 | merger | recall | 问题定位 |
|--------|--------|--------|---------|
| 包含 | 包含 | 包含 | 召回层，检查策略 |
| 包含 | 包含 | 不包含 | 非召回产生 |
| 包含 | 不包含 | — | merger层 |
| 不包含 | — | — | 接入层过滤 |

## 详情日志

用 `requestKey={bizId}-{requestId}-{type}` 查 algoTraceLog:

| type | 内容 |
|------|------|
| `stageScoreInfo` | 各阶段分数 (rankDetail) |
| `stageSkuInfo` | SKU信息 (skuCid1/2/3, skuMainSkuId...) |
| `reRankerDetail` | 重排详情 (itemId+score+策略) |
| `userProfile` | 用户画像 (~20个特征) |
| `postRankResult` | 后排序结果 |
| `requestContext` | 请求上下文 + 实验参数 |

```bash
curl .../algoTraceLog -d '{"requestKey":"40000006-{requestId}-stageScoreInfo","size":1}'
```

## 时间参数

| 接口 | 参数 | 格式 |
|------|------|------|
| casLog | `request_time` | `"yyyy-MM-dd HH:mm:ss.SSS,HH:mm:ss.SSS"` |
| algoTraceLog | `timestampStart`/`End` | Long 毫秒 |
