# postRankResult 日志格式

## 查询参数

```json
{
  "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-postRankResult",
  "size": 1
}
```

**requestKey 格式**: `{bizId}-{requestId}-postRankResult`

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
| postRankerPolicyDetail | object | 后排序策略详情 |

### postRankerPolicyDetail 结构

| 字段 | 类型 | 说明 |
|------|------|------|
| policyDetail | object | 策略详情 |

### policyDetail 结构

包含 5 个数组字段（此示例中为空数组，可能因场景而异）：

| 字段 | 类型 | 说明 |
|------|------|------|
| policyKey | array | 策略Key列表 |
| outputItemScore | array | 输出的item分数列表 |
| outputItemId | array | 输出的item ID列表 |
| policyStatus | array | 策略状态 |
| policyConfig | array | 策略配置 |

### 示例

```json
{
  "hitCount": 1,
  "resultList": [{
    "app": "ai-merge-engine-live",
    "system": "ai-recall-engine",
    "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-postRankResult",
    "requestId": "25c94dcf-7e14-4d98-a268-9f3e8f13a303",
    "env": "prod",
    "group": "ai-merge-engine-live",
    "timestamp": 1780311413507,
    "postRankerPolicyDetail": {
      "policyDetail": {
        "policyKey": [],
        "outputItemScore": [],
        "outputItemId": [],
        "policyStatus": [],
        "policyConfig": []
      }
    }
  }]
}
```
