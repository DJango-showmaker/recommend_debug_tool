# reRankerDetail 日志格式

## 查询参数

```json
{
  "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-reRankerDetail",
  "size": 1
}
```

**requestKey 格式**: `{bizId}-{requestId}-{type}`

**type 可选值**:
- `userProfile` - 用户画像
- `stageScoreInfo` - 阶段分数信息
- `requestContext` - 请求上下文
- `stageSkuInfo` - 阶段 SKU 信息
- `postRankResult` - 后排序结果
- `reRankerDetail` - 重排详情

## 返回结构

查询结果位于 `resultList[0]`，结构如下：

### 顶层字段 (8个)

| 字段 | 类型 | 说明 |
|------|------|------|
| app | string | 应用名称 |
| system | string | 系统名称 |
| requestKey | string | 请求Key |
| requestId | string | 请求ID |
| env | string | 环境 |
| group | string | 分组 |
| timestamp | number | 时间戳 |
| reRankerDetail | object | 重排详情 |

### reRankerDetail 结构

| 字段 | 类型 | 说明 |
|------|------|------|
| propertyDetail | object | 属性详情 |
| policyDetail | object | 策略详情 |

### propertyDetail 结构

| 字段 | 类型 | 说明 |
|------|------|------|
| itemId | array | item ID 列表（约820个） |
| score | array | 对应分数列表（约820个） |

### policyDetail 结构

policyDetail 是对象，包含 6 个数组字段，每个数组长度约 27（对应 27 个策略阶段）：

| 字段 | 类型 | 说明 |
|------|------|------|
| policyKey | array | 策略Key列表 |
| policyType | array | 策略类型列表 |
| outputItemScore | array | 每个策略输出的item分数列表 |
| outputItemId | array | 每个策略输出的item ID列表 |
| policyStatus | array | 策略状态（如 SUCCESS） |
| policyConfig | array | 策略配置（JSON字符串） |

### 示例

```json
{
  "hitCount": 1,
  "resultList": [{
    "app": "ai-merge-engine-live",
    "system": "ai-recall-engine",
    "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-reRankerDetail",
    "requestId": "25c94dcf-7e14-4d98-a268-9f3e8f13a303",
    "env": "prod",
    "group": "ai-merge-engine-live",
    "timestamp": 1780311413507,
    "reRankerDetail": {
      "propertyDetail": {
        "itemId": ["45521873_100234434475", "..."],
        "score": [0, "..."]
      },
      "policyDetail": {
        "policyKey": ["biz-40000006/g_rerank_pile_mainpage_add/RerankDataPrepare___base", "..."],
        "policyType": [0, "..."],
        "outputItemScore": [[0, 0, "..."], "..."],
        "outputItemId": [["45521873_100234434475", "..."], "..."],
        "policyStatus": ["SUCCESS", "..."],
        "policyConfig": ["{...}", "..."]
      }
    }
  }]
}
```
