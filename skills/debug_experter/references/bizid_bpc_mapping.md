---
name: bizid-bpc-mapping
description: 手动维护的 bizId → BPC 对应关系（用户确认的，区别于自动生成的完整列表）
metadata:
  type: reference
---

# bizId → BPC 映射表（手工维护）

> 一个 bizId 可能对应多个 BPC，此文档仅记录用户确认过的对应关系。
> 完整列表见 bpc_cct_config。

## 映射表

| bizId | 场景名称 | 确认的 BPC | 备注 | 确认日期 |
|-------|---------|-----------|------|---------|
| `10000010` | 逛频道沉浸式 | `BPC-20230810-0001` | 逛-沉浸式单feeds | 2026-06-01 |
| `40000006` | 直播-大接口直播间+sku | `BPC-20230725-0001` | （待补充） | 2026-06-01 |

## 排查使用

```bash
# 查接入层日志 → 用 BPC
curl -X POST .../api/datacenter/casLog -d '{"activity_id":"BPC-20230810-0001",...}'

# 查算法层日志 → 用 bizId
curl -X POST .../api/datacenter/algoTraceLog -d '{"bizId":"10000010",...}'
```

## 更新规则

1. 用户告诉 bizId↔BPC 关系时，追加到上表
2. 不覆盖已有记录，只新增
3. 记录确认日期，便于追溯
