# DataCenter HTTP接口参考文档

## 服务信息
- **服务域名**: `http://content.debugtest.info.jd.local:80/api/datacenter/`
- **基础路径**: `/api/datacenter`

## 通用参数
所有接口调用需要包含以下固定参数:
- `client_id`: `recall-engine-forcontent`
- `pos_id`: `1329385`

---

## 基础数据查询接口

### 1. /item - Item信息查询

**功能**: 查询Item的基础信息(作者、时间戳、直播间特征等)

**请求参数**:
```json
{
  "client_id": "recall-engine-forcontent",
  "pos_id": 1329385,
  "item_id": [46360584, 46030858, ...],
  "sku_id": [10074748207269, ...],      // 可选: SKU ID列表
  "use_client": true,
  "field_id": [
    {"feature_name": "real_live_title_v3", "field_id": 32362},
    {"feature_name": "author_id", "field_id": 122},
    {"feature_name": "timestamp", "field_id": 133}
  ]
}
```

**重要**: 必须使用 `use_client: true` 和 `field_id` 方式

**返回格式**:
```json
{
  "46285506": {
    "305": "",           // 作者名称
    "133": 0,            // 时间戳(毫秒,0表示未知)
    "122": 27899562      // 作者ID
  }
}
```

**level_two字段说明**:
- 122: 作者ID
- 133: 时间戳
- 305: 作者名称

---

### 2. /sku - SKU信息查询

**功能**: 查询SKU的详细信息(标题、品牌、类目、价格)

**请求参数**:
```json
{
  "client_id": "recall-engine-forcontent",
  "pos_id": 1329385,
  "item_id": ["100197048237", "100304647682", ...],
  "sku_id": [10074748207269, ...],       // 可选: SKU ID列表
  "use_client": true,
  "field_id": [
    {"feature_name": "sku_title", "field_id": 7},
    {"feature_name": "brand", "field_id": 21},
    {"feature_name": "category", "field_id": 26},
    {"feature_name": "price", "field_id": 27}
  ]
}
```

**重要**: 必须使用 `use_client: true` 和 `field_id` 方式

**返回格式**:
```json
{
  "10093425595938": {
    "coverUrl": "jfs/t1/238334/29/637/125041/6538bf7dFb2cacb6e/960915a3352a30f3.jpg",
    "skuFeatures": {
      "21": "Eve Stone SPECIAL GIRL LIKE YOU",  // 品牌
      "7": "Eve Stone SPECIAL GIRL LIKE YOU六一...", // 商品标题
      "26": "仿真/过家家玩具",                    // 类目
      "27": 159.9                               // 价格
    }
  }
}
```

**level_two字段说明**:
- 7: 商品标题
- 21: 品牌
- 26: 类目
- 27: 价格

---

### 3. /user - 用户信息查询

**功能**: 查询用户信息

**请求参数**:
```json
{
  "client_id": "recall-engine-forcontent",
  "pos_id": 1329385,
  "pin": "jd_5d4435e1332b1",
  "use_client": true,
  "field_id": [
    {"feature_name": "user_feature_1", "field_id": 100},
    {"feature_name": "user_feature_2", "field_id": 101}
  ]
}
```

**重要**: 必须使用 `use_client: true` 和 `field_id` 方式

**返回格式**: `Map<Long, Map<String, Object>>`

---

### 4. /item_author - Item作者信息查询

**功能**: 查询Item的作者信息

**请求参数**:
```json
{
  "item_id": [46360584, 46030858, ...],
  "author_id": [27315352, 27172925, ...]
}
```

**注意**: 此接口不使用use_client和field_id参数

**返回格式**: `Map<Long, Map<String, Object>>`

---

### 5. /item_sku - Item-SKU关联查询

**功能**: 查询Item与SKU的关联关系

**请求参数**:
```json
{
  "client_id": "recall-engine-forcontent",
  "pos_id": 1329385,
  "item_id": [46360584, ...],
  "sku_id": [10074748207269, ...],
  "use_client": true,
  "field_id": [
    {"feature_name": "sku_title", "field_id": 7},
    {"feature_name": "price", "field_id": 27}
  ]
}
```

**重要**: 必须使用 `use_client: true` 和 `field_id` 方式

**返回格式**: `Map<Long, Map<String, Object>>`

---

## 日志查询接口

### 6. /casLog - 接入服务日志

**功能**: 查询content_access_service的出入参日志

**请求参数**:
```json
{
  "pin": "westmings",
  "activity_id": "BPC-20230810-0001",
  "pre_state": "出入参",
  "request_time": "2026-06-01 00:00:00.000,2026-06-02 00:00:00.000",
  "size": 5000
}
```

**支持的全部查询参数**:
| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| `pin` | string | 否 | 用户pin |
| `activity_id` | string | 否 | BPC编码，别名 `activityId` |
| `pre_state` | string | 否 | 日志阶段：`出入参`/`算法接口返回`/`FilterOp` 等 |
| `request_time` | string | 否 | 时间范围，逗号分隔 `"start,end"`。**格式含毫秒** `yyyy-MM-dd HH:mm:ss.SSS` |
| `requestId` | string | 否 | 精确匹配请求ID，别名 `request_id` |
| `trace_id` | string | 否 | Trace ID，别名 `traceId` |
| `bizId` | string | 否 | 业务场景ID |
| `channel` | string | 否 | 渠道 |
| `uuid` | string | 否 | 设备UUID |
| `size` | int | 否 | 返回数量，默认100 |

**返回格式**:
```json
{
  "hitCount": 1,
  "resultList": [{
    "requestId": "b9110731-71b4-4f01-a64b-01773ea84935",
    "trace_id": "6569173.38209.17800906913213286",
    "pin": "199520861",
    "uuid": "867633021311568-...",
    "dt": "2026-05-30",
    "request_time": "2026-05-30 07:06:50.970",
    "pre_state": "算法接口返回",
    "app_name": "flow-content-access-service",
    "request": "{...JSON字符串...}",
    "response": "{...JSON字符串...}"
  }],
  "hitCountRelation": "EQUAL_TO"
}
```

**关键字段**:
- `request`: 请求参数(JSON字符串),包含pin、bizId、pageSize、uuid等
- `response`: 返回结果(JSON字符串),包含abTag实验信息
- `pre_state`: 日志阶段(出入参/算法接口返回)

---

### 7. /algoTraceLog - 算法Trace日志

**功能**: 查询merger算法层的详细trace信息

**⚠️ 重要**: 查询时必须带上 `bizId` 参数

**支持的全部查询参数**:
| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| `requestId` | string | 否 | 请求ID |
| `bizId` | string | **是** | 业务场景ID |
| `pin` | string | 否 | 用户pin |
| `traceId` | string | 否 | Trace ID |
| `timestampStart` | long | 否 | 起始时间戳（**毫秒**），别名 `startTime` |
| `timestampEnd` | long | 否 | 结束时间戳（**毫秒**），别名 `endTime` |
| `size` | int | 否 | 返回数量 |

**请求参数**(查询特定requestId):
```json
{
  "requestId": "bd0080d4-ec28-415b-a6e2-53848065b34b",
  "bizId": "40000006",
  "timestampStart": 1780358960000,
  "timestampEnd": 1780359000000,
  "size": 1
}
```

**请求参数**(查询用户记录):
```json
{
  "pin": "westmings",
  "bizId": "40000006",
  "size": 100
}
```

**请求参数**(模式2 - requestKey):
```json
{
  "requestKey": "40000006-bd0080d4-ec28-415b-a6e2-53848065b34b-stageResult",
  "size": 1
}
```

**返回格式**:
```json
{
  "hitCount": 1,
  "resultList": [{
    "app": "ai-merge-engine-live",
    "request": "{...JSON字符串...}",
    "response": {
      "itemId": ["45301567"],
      "score": [0.91],
      "itemAttr": [{
        "id": "46302400",
        "author_id": "27315352",
        "recall_channel": "SKU",
        "recallScore": "90.0",
        "score": "0.4127...",
        "poolId": "1501",
        "roadGroupName": "ICF_i2l_offline_core",
        "extData": "{...}"
      }]
    },
    "bizId": "40000006",
    "pin": "jd_5d4435e1332b1",
    "requestId": "bd0080d4-ec28-415b-a6e2-53848065b34b",
    "reqCostTime": 153,
    "timestamp": 1780219772712,
    "env": "prod",
    "system": "ai-recall-engine",
    "group": "ai-merge-engine-live",
    "uuid": "xxx",
    "dt": "2026-06-01",
    "logId": "xxx",
    "request_id": "xxx",
    "searchQuery": "",
    "dataVersion": "xxx",
    "dataType": "xxx"
  }],
  "hitCountRelation": "EQUAL_TO"
}
```

**关键字段**:
- **顶层字段**: `app`, `request`, `response`, `bizId`, `pin`, `requestId`, `reqCostTime`, `timestamp`, `env`, `system`, `group`, `uuid`, `dt`, `logId`, `request_id`, `searchQuery`, `dataVersion`, `dataType`
- **response.itemId**: 推荐的item ID列表
- **response.score**: 对应item的排序分数
- **response.itemAttr**: 每个item的详细属性
  - `id`: item ID
  - `author_id`: 作者ID
  - `recall_channel`: 召回渠道（如ICF、SKU、hot等）
  - `recallScore`: 召回分数
  - `score`: 最终排序分数
  - `poolId`: 池ID
  - `roadGroupName`: 召回路名称
  - `extData`: 扩展数据（JSON字符串）
  - `rankerScore`: 排序器分数
  - `modelScore`: 模型分数
  - `status`: 状态
  - `live_*` 系列字段：直播间相关特征

---

### 8. /algoDebugLog - 算法Debug日志

**功能**: 查询merger算法层的调试日志

**请求参数**:
```json
{
  "requestId": "ce46d818-265a-4c80-9c04-a6bb0a09bfbd",
  "size": 10000,
  "traceId": ""
}
```

**返回格式**:
```json
{
  "hitCount": 1,
  "resultList": [{
    "dt": "2026-05-30",
    "traceId": "6992513.41919.17800712758362804",
    "logTimestamp": 1780071276050,
    "pin": "jdjr",
    "requestId": "adef0746-8477-4d2e-bd51-eda6892a6800",
    "host": "6.165.121.36",
    "logText": "2026-05-30 00:14:36.012|WARN|V2|...|policy es config error..."
  }],
  "hitCountRelation": "EQUAL_TO"
}
```

**关键字段**:
- `logText`: 完整日志文本,包含时间戳、日志级别、错误信息等

---

### 9. /recallLog - 召回日志

**功能**: 查询recall-basic-engine的召回结果和曝光去重信息

**请求参数**:
```json
{
  "bizId": "",
  "pin": "",
  "requestId": "ce46d818-265a-4c80-9c04-a6bb0a09bfbd",
  "traceId": ""
}
```

**返回格式**:
```json
{
  "hits": {
    "total": {"value": 10000, "relation": "gte"},
    "hits": [{
      "_source": {
        "recall_result": ["1182248151", "1186165833"],
        "request_log": {
          "pin": "jd_TpvyYpaqcWQV",
          "requestId": "fa2ed6ec-7a33-4099-b945-a11ade2ea791",
          "params": {...}
        },
        "navi_filter_user_history_7_days_expo": ["10196594532391"],
        "request param filter info": {
          "sku": {
            "commonFilter": [],
            "navi_filter_user_history_7_days_expo": ["10196594532391"]
          },
          "content": {
            "commonFilter": [],
            "filters_ROAM_down_page_expo": ["1125177218"]
          }
        },
        "app": "recall-basic-engine",
        "trace_id": "9761160.42034.17800841194718943",
        "group": "botbar-recall-lbht"
      }
    }]
  }
}
```

**关键字段**:
- `recall_result`: 召回的SKU列表
- `navi_filter_user_history_7_days_expo`: 7天曝光过滤列表
- `request param filter info`: 请求参数中的过滤信息
- 其他filter字段: 各种曝光去重数据

---

## 调用示例

### 查询SKU信息
```bash
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/sku \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "item_id": ["100197048237"],
    "use_client": true,
    "field_id": [
      {"feature_name": "sku_title", "field_id": 7},
      {"feature_name": "brand", "field_id": 21},
      {"feature_name": "category", "field_id": 26},
      {"feature_name": "price", "field_id": 27}
    ]
  }'
```

### 查询Item信息(直播间title)
```bash
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/item \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "item_id": [45555901],
    "use_client": true,
    "field_id": [
      {"feature_name": "real_live_title_v3", "field_id": 32362}
    ]
  }'
```

### 查询用户信息
```bash
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/user \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "pin": "jd_5d4435e1332b1",
    "use_client": true,
    "field_id": [
      {"feature_name": "user_feature_1", "field_id": 100}
    ]
  }'
```

### 查询Item-SKU关联
```bash
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/item_sku \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "item_id": [45555901],
    "sku_id": [10074748207269],
    "use_client": true,
    "field_id": [
      {"feature_name": "sku_title", "field_id": 7},
      {"feature_name": "price", "field_id": 27}
    ]
  }'
```

### 查询Item作者信息
```bash
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/item_author \
  -H "Content-Type: application/json" \
  -d '{
    "item_id": [45555901],
    "author_id": [27315352]
  }'
```

### 查询接入服务日志
```bash
curl -X POST http://{domain}/api/datacenter/casLog \
  -H "Content-Type: application/json" \
  -d '{
    "pre_state": "出入参",
    "requestId": "b9110731-71b4-4f01-a64b-01773ea84935",
    "size": 10000
  }'
```

### 查询召回日志
```bash
curl -X POST http://{domain}/api/datacenter/recallLog \
  -H "Content-Type: application/json" \
  -d '{
    "bizId": "",
    "pin": "jd_TpvyYpaqcWQV",
    "requestId": "",
    "traceId": ""
  }'
```
