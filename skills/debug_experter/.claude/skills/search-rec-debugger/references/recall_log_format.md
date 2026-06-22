# recallLog 召回日志格式

## 查询参数

```json
{
  "requestId": "e7763624-a40d-4e32-ba77-e4237a1544da"
}
```

**注意**: 一个 `requestId` 可能查询出**多条**召回日志记录（不同 bizId/group）。

## 字段说明

### 核心字段

| 字段 | 说明 |
|------|------|
| recall_result | 召回结果的 ID 列表，逗号分隔的字符串格式 |
| request_log | 召回服务的请求参数 |
| bizId | 召回服务请求的业务场景 ID |
| trace_id | 用于串联全链路日志的标识（不同于 requestId） |

### 过滤相关字段

**带 `filter` 字样的 key**：用于过滤的数据，排查问题时非常重要

**带 `expo` 字样的数据**：曝光过滤数据
- `navi_filter_user_history_7_days_expo`: 7天曝光过滤列表
- `filters_ROAM_navi_fake_expo`: 导航假曝光过滤
- `filters_ROAM_down_page_expo`: 下拉页曝光过滤

**带 `jimKey` 字样的 key**：可用于查询 JimDB
- `navi_filter_user_history_7_days_expo jimKey`
- `filters_ROAM_navi_fake_expo jimKey`
- `filters_ROMA_down_page_expo jimKey`

### 用户行为触发字段

| 字段 | 说明 |
|------|------|
| user_sku_behavior_order_trigger | 用户SKU行为-下单触发 |
| user_sku_behavior_browse_trigger | 用户SKU行为-浏览触发 |
| user_sku_behavior_follow_trigger | 用户SKU行为-关注触发 |
| user_sku_behavior_cart_trigger | 用户SKU行为-加车触发 |

## 返回结构

查询结果位于 `resultList` 数组中，可能包含多条记录。

### 每条记录的字段

| 字段 | 类型 | 说明 |
|------|------|------|
| recall_result | string | 召回结果ID，逗号分隔 |
| request_log | object | 请求参数 |
| navi_filter_user_history_7_days_expo | array | 7天曝光过滤列表 |
| bsUpdateTime | number | BS更新时间 |
| dt | string | 日期 |
| pin | string | 用户ID |
| host | string | 主机IP |
| bizId | string | 业务场景ID |
| request param filter info | object | 请求参数过滤信息 |
| filters_ROAM_navi_fake_expo jimKey | string | 假曝光过滤 jimKey |
| group | string | 召回分组 |
| user_sku_behavior_order_trigger | array | 下单触发 |
| timestamp | number | 时间戳 |
| app | string | `recall-basic-engine` |
| trace_id | string | Trace ID |
| filters_ROMA_down_page_expo jimKey | string | 下拉页曝光过滤 jimKey |
| user_sku_behavior_browse_trigger | array | 浏览触发 |
| is_debug | boolean | 是否调试 |
| env | string | 环境 |
| md5Pin | string | 用户MD5标识 |
| user_sku_behavior_follow_trigger | array | 关注触发 |
| filters_ROAM_navi_fake_expo | array | 假曝光过滤列表 |
| system | string | `content-distribute` |
| filters_ROAM_down_page_expo | array | 下拉页曝光过滤列表 |
| navi_filter_user_history_7_days_expo jimKey | string | 7天曝光过滤 jimKey |
| user_sku_behavior_cart_trigger | array | 加车触发 |
| request_id | string | 请求ID |

### request_log 结构

| 字段 | 说明 |
|------|------|
| isDebug | 是否调试 |
| pin | 用户ID |
| requestId | 请求ID |
| bizId | 业务场景 |
| subPoolId | 子池ID |
| params | 请求参数 |
| uuid | 设备UUID |
| pageNum | 页码 |

### request param filter info 结构

| 字段 | 说明 |
|------|------|
| sku | SKU过滤信息 |
| content | 内容过滤信息 |

## 排查问题指南

1. **定位问题 item**：检查 `recall_result` 中是否包含问题 item
2. **分析曝光过滤**：检查带 `expo` 的 filter 字段，确认曝光去重是否生效
3. **验证 JimDB 数据**：使用 `jimKey` 查询 JimDB 验证曝光数据
4. **全链路追踪**：使用 `trace_id` 串联召回层 → 算法层 → 接入层日志

## 注意事项

- 一个 `requestId` 可能返回**多条**召回日志记录（不同 bizId/group）
- `recall_result` 是逗号分隔的字符串，需要 split 解析
- 返回格式为 `{resultList: [...]}`，不是 ES 原生格式

## 示例

```json
{
  "resultList": [
    {
      "recall_result": "1032855092_100280924208,1032743851_100280924208,...",
      "request_log": {
        "pin": "jd_7331377c696ca",
        "requestId": "e7763624-a40d-4e32-ba77-e4237a1544da",
        "bizId": "botbar_recent_user_behavior_recall_pool_expand"
      },
      "bizId": "botbar_recent_user_behavior_recall_pool_expand",
      "group": "botbar-recall-lblf",
      "pin": "jd_7331377c696ca",
      "trace_id": "8679317.42034.17801576919459569",
      "app": "recall-basic-engine",
      "navi_filter_user_history_7_days_expo": [...],
      "filters_ROAM_down_page_expo": [...]
    }
  ]
}
```
