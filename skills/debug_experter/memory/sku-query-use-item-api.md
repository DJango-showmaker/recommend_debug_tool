---
name: sku-query-use-item-api
description: SKU特征查询使用 /item 接口，不要用 /sku 接口
metadata:
  type: feedback
---

SKU 特征查询统一使用 `/item` 接口（`/api/datacenter/item`），不再使用 `/sku` 接口。

**Why:** /sku 接口持续 500，/item 接口支持 SKU ID 作为 item_id 参数。

**How to apply:**
```bash
curl -s -X POST .../api/datacenter/item \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "item_id": [100221187943],
    "use_client": true,
    "field_id": [
      {"feature_name": "cid1", "field_id": 20029}
    ]
  }'
```
