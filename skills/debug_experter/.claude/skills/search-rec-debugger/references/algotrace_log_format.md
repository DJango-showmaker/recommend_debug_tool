# algoTraceLog 日志格式

## 查询参数

```json
{
  "requestId": "25c94dcf-7e14-4d98-a268-9f3e8f13a303",
  "bizId": "40000006",
  "size": 1
}
```

**注意**: 查询时必须带上 `bizId` 参数。时间过滤用 `timestampStart`/`timestampEnd`（毫秒 Long）。

## 简化展示格式

```
time     dataVersion  pin  bizId  requestId  cost  items(N): [id1, id2, ...]
```

### 字段说明

| 字段 | 说明 | 示例 |
|------|------|------|
| `time` | 可读时间 `HH:MM:SS` | `14:13:07` |
| `dataVersion` | 数据版本（字符串） | `1.0` |
| `pin` | 用户ID | `westmings` |
| `bizId` | 业务场景 | `40000006` |
| `requestId` | 请求ID | `83c41782-...` |
| `cost` | 耗时 | `112ms` |
| `items(N)` | N个itemId列表 | `42179246, 42081055, ...` |

## 返回结构

查询结果位于 `resultList[0]`，结构如下：

### 顶层字段 (18个)

| 字段 | 类型 | 说明 |
|------|------|------|
| app | string | 应用名称，如 `ai-merge-engine-live` |
| request | string | 请求参数（JSON字符串） |
| response | object | 响应结果 |
| bizId | string | 业务场景ID |
| pin | string | 用户ID |
| requestId | string | 请求ID |
| reqCostTime | number | 请求耗时（毫秒） |
| timestamp | number | 时间戳（毫秒） |
| env | string | 环境 |
| system | string | 系统名称 |
| group | string | 分组 |
| uuid | string | 用户设备UUID |
| dt | string | 日期，如 `2026-06-01` |
| logId | string | 日志ID |
| request_id | string | 请求ID（冗余） |
| searchQuery | string | 搜索词 |
| dataVersion | string | 数据版本 |
| dataType | string | 数据类型 |

### response 字段 (21个)

| 字段 | 类型 | 说明 |
|------|------|------|
| itemId | array | 推荐 item ID 列表 |
| score | array | 对应 item 的排序分数 |
| itemAttr | array | 每个 item 的详细属性 |
| productWord | string | 产品词 |
| pv_ctr | string | PV CTR |
| pv_ecpm | string | PV ECPM |
| pv_cvr | string | PV CVR |
| pv_gmv | string | PV GMV |
| deliverMode | string | 配送模式 |
| itemExt | string | item 扩展信息 |
| newProductWord | string | 新产品词 |
| poolIds | array | 池ID列表 |
| imgUrl | string | 图片URL |
| vid | string | 视频ID |
| vspu | string | VSPU |
| origin_score | array | 原始分数 |
| spuId | array | SPU ID |
| cate1Id | string | 一级类目 |
| cate2Id | string | 二级类目 |
| cate3Id | string | 三级类目 |
| skuId | array | SKU ID |

### itemAttr 字段 (45个)

每个 itemAttr 对象包含以下字段：

| 字段 | 说明 |
|------|------|
| id | item ID |
| author_id | 作者ID |
| recall_channel | 召回渠道（如 `ICF`, `SKU`, `hot`） |
| recallScore | 召回分数 |
| score | 最终排序分数 |
| poolId | 池ID |
| roadGroupName | 召回路名称 |
| extData | 扩展数据（JSON字符串） |
| rankerScore | 排序器分数 |
| modelScore | 模型分数 |
| status | 状态 |
| itemType | item 类型 |
| type | 类型 |
| biType | BI类型 |
| priority | 优先级 |
| recallId | 召回ID |
| recallWeight | 召回权重 |
| deliverMode | 配送模式 |
| live_type | 直播类型 |
| live_rt_status | 直播实时状态 |
| live_authorId | 主播ID |
| live_author_level | 主播等级 |
| live_author_leave_v1 | 主播是否离开 |
| live_author_pic | 主播头像 |
| live_author_feature | 主播特征 |
| live_template_id | 直播模板ID |
| live_skuType | 直播SKU类型 |
| liveSkuDataSet | 直播SKU数据集 |
| skuDataSet | SKU数据集 |
| authorDataSet | 作者数据集 |
| result_image_url | 结果图片URL |
| min_index_image | 最小索引图片 |
| flash_sale_room_tag | 秒杀房间标签 |
| is_sensitive_for_minors | 未成年人敏感标识 |
| zoom_crop_xy | 裁剪坐标 |
| rank_map | 排序映射 |
| extMap | 扩展映射 |
| __UNION_KEY_EXTRACT__ | 联合键提取 |
| biMessage | BI消息 |
| biMessageBak | BI消息备份 |
| uctr_t5liveRoom_v1 | 5分钟UCTR |
| uctr_t10liveRoom_v1 | 10分钟UCTR |
| uctr_t15liveRoom_v1 | 15分钟UCTR |
| uctr_t30liveRoom_v1 | 30分钟UCTR |
| poolIds | 池ID列表 |

### 示例

```json
{
  "hitCount": 1,
  "resultList": [{
    "app": "ai-merge-engine-live",
    "requestId": "25c94dcf-7e14-4d98-a268-9f3e8f13a303",
    "bizId": "40000006",
    "pin": "westmings",
    "reqCostTime": 157,
    "timestamp": 1780311413507,
    "response": {
      "itemId": ["45521873_100234434475", "..."],
      "score": [0.4128, "..."],
      "itemAttr": [{
        "id": "46372769",
        "author_id": "561658",
        "recall_channel": "SKU",
        "recallScore": "103.1853",
        "score": "0.4128089887640449",
        "poolId": "1501",
        "roadGroupName": "sid_score_merge_i2i_mid"
      }]
    }
  }]
}
```
