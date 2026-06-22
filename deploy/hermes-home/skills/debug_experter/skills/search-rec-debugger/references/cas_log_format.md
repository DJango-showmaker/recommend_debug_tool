# casLog 接入层日志格式

## 查询参数

```json
{
  "requestId": "10108102552-128253-1780183102184",
  "size": 100
}
```

也可使用 `pre_state` 过滤：
```json
{
  "pre_state": "出入参",
  "requestId": "xxx",
  "size": 100
}
```

## 字段说明

### 顶层字段

| 字段 | 类型 | 说明 |
|------|------|------|
| request | string | 请求参数（JSON字符串） |
| response | string | 响应结果（JSON字符串） |
| trace_id | string | Trace ID，用于串联全链路日志 |
| requestId | string | 请求ID |
| request_id | string | 请求ID（冗余） |
| pin | string | 用户ID |
| uuid | string | 设备UUID |
| dt | string | 日期 |
| request_time | string | 请求时间 |
| app_name | string | 应用名称（`flow-content-access-service`） |
| sub_app_name | string | 子应用名称（`content-access-service`） |
| host_ip | string | 主机IP |
| pre_state | string | 日志阶段（`出入参` / `算法接口返回`） |
| desc | string | 描述（同 pre_state） |
| channel | string | 渠道 |
| activity_id | string | 活动ID（bizId） |
| request_date | string | 请求日期 |
| business_line | string | 业务线 |

### request 字段（JSON字符串）

解析后包含：
- `commonFilter`: 通用过滤列表
- `channel`: 渠道
- `pageSize`: 每页数量
- `type`: 类型
- `uuid`: 设备UUID
- `pageNum`: 页码
- `pin`: 用户ID
- `bizId`: 业务场景
- `recallTime`: 召回时间
- `requestData`: 请求数据
- 等其他参数

### response 字段（JSON字符串）

解析后包含：
- `ext.abTag`: AB实验标签
- `ext.expids`: 实验ID列表
- `resultData.data`: 推荐结果数据
- `resultData.pageNum`: 页码
- `resultData.pageSize`: 每页数量
- `resultData.hasMore`: 是否有更多
- 等其他字段

## 注意事项

- `request` 和 `response` 均为 JSON 字符串，需要二次解析
- `pre_state` 区分日志阶段：`出入参` 表示请求入参，`算法接口返回` 表示算法返回
- `trace_id` 用于串联全链路日志（接入层 → 算法层 → 召回层）
- `channel` 字段可能为 `#` 等特殊字符

## 简化展示格式

排查时优先展示以下字段：

| 字段 | 来源 | 说明 |
|------|------|------|
| `request_time` | 顶层 | 请求时间 |
| `pre_state` | 顶层 | 日志阶段 |
| `pin` | 顶层 | 用户ID |
| `activity_id` | 顶层 | BPC编码 |
| `requestId`/`request_id` | 顶层 | 请求ID |
| `trace_id` | 顶层 | 全链路Trace ID |
| `business_line` | 顶层 | 业务线（放最后，展示完整值） |

列展示模板：
```
request_time  pre_state  pin  activity_id  request_id  trace_id  business_line
```

## 示例

```json
{
  "hitCount": 1,
  "resultList": [{
    "request": "{\"channel\":\"FRONTPAGE\",\"pageSize\":25,...}",
    "response": "{\"ext\":{\"abTag\":{...}},\"resultData\":{...}}",
    "trace_id": "4079896.41919.17801831021943443",
    "requestId": "10108102552-128253-1780183102184",
    "pin": "jd_ekEqIHPWPdZM",
    "pre_state": "算法接口返回",
    "app_name": "flow-content-access-service"
  }]
}
```
