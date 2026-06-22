---
name: guang-pindao-immersive-bizid
description: 逛频道沉浸式场景对应的 bizId 和 BPC
metadata:
  type: reference
---

逛频道沉浸式场景：
- bizId = `10000010`（视频-沉浸式A版）
- BPC = `BPC-20230810-0001`（逛-沉浸式单feeds）

## 链路关系

```
客户端请求 activityId=BPC-20230810-0001
  → 接入层查 BPC 配置，遍历 CCT
    → CCT-2023-0810-0001，bizId=10000010
      → merger(ai-merge-engine-video) 执行算法策略
```

## casLog 查询

用 `activity_id=BPC-20230810-0001` 查接入层日志。
用 `bizId=10000010` 查 algoTraceLog/recallLog。
