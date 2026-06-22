---
name: sku-feature-lookup-rule
description: SKU特征查询规则 — 先搜CSV再调API，不凭猜测
metadata:
  type: feedback
---

## 规则

查询 SKU 特征时，**必须先 grep CSV 找到正确的 feature_name 和 field_id**，再调用 `/sku` 接口。不要凭记忆猜 field_id。

**Why:** 之前查"三级类目"时直接用 `category:26`，但实际对应的是 `cid3:20031`。CSV 中有 230 个特征，只有先搜索才能找到准确映射。
**How to apply:** 
1. `grep "用户说的关键词" public_sku_feature_data.csv`
2. 确认 feature_name 和 field_id
3. 再调 API

## 常见映射

| 用户说 | 实际特征 | field_id |
|--------|---------|----------|
| 一级类目/品类 | cid1 | 20029 |
| 一级类目名称 | cid1_name | 21332 |
| 二级类目/品类 | cid2 | 20030 |
| 三级类目/品类 | cid3 | 20031 |

## 注意

`sku_title(7)`、`category(26)`、`brand(21)`、`price(27)` 不在公域CSV中，是旧的特征ID。
