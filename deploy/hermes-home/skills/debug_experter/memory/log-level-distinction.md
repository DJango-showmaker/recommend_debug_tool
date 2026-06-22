---
name: log-level-distinction
description: 各层日志名称——casLog是接入层，algoTraceLog是算法层
metadata:
  type: reference
---

## 日志对应关系

| 接口 | 服务层 | 索引 | 内容 |
|------|--------|------|------|
| `/casLog` | **接入层** (content_access_service) | content_rec_access_log | 请求出入参、过滤、PK |
| `/algoTraceLog` | **算法层** (merger) | content_rec_algo_log | 算法策略、召回结果、排序 |
| `/algoDebugLog` | 算法层调试 | content_rec_algo_debug_log | 调试日志 |
| `/recallLog` | **召回层** (recall-basic-engine) | content_pv_log | 召回结果、曝光去重 |

## 注意

- casLog ≠ 算法日志，casLog 是接入层
- algoTraceLog 是算法层日志
- 两者不能混淆
