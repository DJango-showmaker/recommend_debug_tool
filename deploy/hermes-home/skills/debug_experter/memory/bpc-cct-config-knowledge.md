---
name: bpc-cct-config-knowledge
description: 接入层 activityId(BPC) 与 CCT/bizId 的映射配置
metadata:
  type: reference
---

## 配置文件

路径: `../bpc_cct_config`

## 架构关系

```
接入层请求的 activityId (BPC-xxx) → BPC 配置 → 多个 CCT → 每个 CCT 有自己的 bizId
```

- **BPC (activityId)**: 接入层定义的一个推荐点位，如 `BPC-20230725-0001`
- **CCT**: 一个 BPC 点位下的每路召回配置，每个 CCT 包含 `bizId` 字段
- **bizId**: merger 调用时需要使用的业务场景 ID

## 请求链路

```
客户端请求 activityId → 接入层查 BPC 配置 → 遍历 CCT 列表 → 
每个 CCT 带上自己的 bizId 去调用 merger → merger 返回结果 → 
接入层合并结果返回客户端
```

## 配置结构

```json
{
  "BPC-xxx": {
    "name": "点位名称",
    "ccts": [
      {
        "id": "CCT-xxx",
        "bizId": "10000010",  // 这就是 merger 需要的 bizId
        "algorithmType": "JD_VIDEO",
        "invokeType": "1",     // 1=保量, 2=非保量
        "channel": "ROAM",
        "poolId": [...],
        "filterCodes": [...],
        "resourceType": "...",
        ...
      }
    ]
  }
}
```

## 如何在 casLog 中使用

casLog 的 `activity_id` 字段 = BPC 的 `activityId`。
要找到 bizId=10000010 的请求，需要：
1. 先查 bpc_cct_config，找到哪些 BPC 引用了 bizId=10000010
2. 用这些 BPC 的 activityId 去 casLog 查询
