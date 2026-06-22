---
name: bizid-bpc-mapping-canonical
description: 排查核心：bizId与BPC(activityId)的手工映射表，casLog用BPC查，algoTraceLog用bizId查
metadata:
  type: reference
---

## 为什么这是排查核心

```
客户端告诉你的: "逛频道沉浸式有问题"
                         │
                         ▼
              ┌──────────────────────┐
              │ 查此表: 场景 → bizId + BPC │
              └──────────────────────┘
                         │
          ┌──────────────┴──────────────┐
          ▼                              ▼
   casLog 用 BPC 查              algoTraceLog 用 bizId 查
   (接入层日志)                   (算法层日志)
```

没有这个映射，只能从 bpc_cct_config 暴力搜索所有可能的 BPC。

## 映射

| bizId | 场景 | BPC (activityId) |
|-------|------|-----------------|
| `10000010` | 逛频道沉浸式 | `BPC-20230810-0001` |
| `40000006` | 直播-大接口直播间+sku | `BPC-20230725-0001` |

## 怎么查

```bash
# 接入层 → 用 BPC (activity_id)
curl .../casLog -d '{"activity_id":"BPC-20230810-0001","pin":"westmings"}'

# 算法层 → 用 bizId
curl .../algoTraceLog -d '{"bizId":"10000010","pin":"westmings"}'
```

## 维护

来源: 用户手工确认。完整文件: [[bizid_bpc_mapping]]
