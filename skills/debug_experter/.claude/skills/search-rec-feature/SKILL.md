---
name: search-rec-feature
description: >
  查询 SKU(商品) 或 Item(直播/视频) 的特征值。
  当用户提到SKU特征、Item特征、直播间标题、类目查询时触发。
---

# 特征查询

**查询 SKU 或 Item 的特征值。**

## 核心规则

**先 grep CSV → 再调 API。** 不凭记忆猜 field_id。

## SKU 特征（商品）

数据: `public_sku_feature_data.csv` (230个特征)

```bash
# 搜索特征
grep "三级品类" public_sku_feature_data.csv

# 查询
curl .../item -d '{"item_id":[100221187943],"use_client":true,
  "field_id":[{"feature_name":"cid3","field_id":20031}]}'
```

### 常用 SKU 特征

| 特征 | feature_name | field_id |
|------|-------------|----------|
| 一级品类 | cid1 | 20029 |
| 二级品类 | cid2 | 20030 |
| 三级品类 | cid3 | 20031 |
| 销量 | sales_total3 | 73485 |
| 好评率 | good_cmt_rate | 74494 |
| 品牌分层 | brand_level_pub | 75211 |

## Item 特征（直播/视频）

数据: `content_feature_data.csv` (2917个特征)

```bash
grep "直播间" content_feature_data.csv
```

### 常用 Item 特征

| 特征 | feature_name | field_id |
|------|-------------|----------|
| 直播间标题 | real_live_title_v3 | 32362 |
| 直播间状态 | status | 22317 |
| 作者ID | author_id | 122 |

## 查询接口

SKU 和 Item 都走 `/api/datacenter/item`（不是 `/sku`）。

```bash
curl -s http://content.debugtest.info.jd.local:80/api/datacenter/item \
  -H "Content-Type: application/json" \
  -d '{"client_id":"recall-engine-forcontent","pos_id":1329385,
       "item_id":[ID],"use_client":true,
       "field_id":[{"feature_name":"xxx","field_id":123}]}'
```

参考: `references/sku_feature_reference.md`, `references/item_feature_reference.md`
