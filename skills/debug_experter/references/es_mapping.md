# ES日志Mapping说明

## 概述
推荐系统链路日志存储在4个Elasticsearch索引中,所有索引使用ES 7.17.4版本。

---

## 1. content_rec_access_log (接入服务日志)

**索引别名**: `content_rec_access_log`  
**分片数**: 72分片

**用途**: 存储content_access_service的出入参日志

**核心字段**:
```json
{
  "trace_id": {"type": "keyword"},      // 链路追踪ID
  "requestId": {"type": "keyword"},     // 请求ID
  "pin": {"type": "keyword"},           // 用户ID
  "uuid": {"type": "keyword"},          // 设备ID
  "bizId": {"type": "keyword"},         // 业务ID
  "dt": {"type": "keyword"},            // 日期
  "request_time": {"type": "date"},     // 请求时间
  "pre_state": {"type": "keyword"},     // 日志状态
  "request": {"type": "text"},          // 请求参数(JSON字符串)
  "response": {"type": "text"},         // 返回结果(JSON字符串)
  "app_name": {"type": "keyword"},      // 应用名称
  "host_ip": {"type": "ip"}             // 服务器IP
}
```

---

## 2. content_rec_algo_log (算法Trace日志)

**索引别名**: `content_rec_algo_log`  
**分片数**: 72分片

**用途**: 存储merger算法层的trace信息

**核心字段**:
```json
{
  "traceId": {"type": "keyword"},       // 链路追踪ID
  "requestId": {"type": "keyword"},     // 请求ID
  "bizId": {"type": "keyword"},         // 业务ID
  "pin": {"type": "keyword"},           // 用户ID
  "dt": {"type": "keyword"},            // 日期
  "logTimestamp": {"type": "long"},     // 日志时间戳(毫秒)
  
  "request": {                          // 请求参数(嵌套类型)
    "type": "nested",
    "properties": {
      "channel": {"type": "keyword"},
      "pageSize": {"type": "integer"},
      "poolIds": {"type": "keyword"}
    }
  },
  
  "response": {                         // 返回结果(嵌套类型)
    "type": "nested",
    "properties": {
      "itemId": {"type": "keyword"},
      "score": {"type": "float"},
      "itemAttr": {                     // item属性
        "type": "nested",
        "properties": {
          "id": {"type": "keyword"},
          "recall_channel": {"type": "keyword"},
          "recallScore": {"type": "float"},
          "score": {"type": "float"}
        }
      }
    }
  },
  
  "searchQuery": {"type": "text"},      // 搜索词
  "app": {"type": "keyword"},           // 应用名称(ai-merge-engine-live)
  "env": {"type": "keyword"},           // 环境(pro/prod)
  "reqCostTime": {"type": "integer"}    // 请求耗时(毫秒)
}
```

---

## 3. content_rec_algo_debug_log (算法Debug日志)

**索引别名**: `content_rec_algo_debug_log`  
**分片数**: 72分片

**用途**: 存储merger算法层的调试日志

**核心字段**:
```json
{
  "traceId": {"type": "keyword"},       // 链路追踪ID
  "requestId": {"type": "keyword"},     // 请求ID
  "pin": {"type": "keyword"},           // 用户ID
  "dt": {"type": "keyword"},            // 日期
  "logTimestamp": {"type": "long"},     // 日志时间戳(毫秒)
  "logText": {"type": "text"},          // 日志文本内容
  "host": {"type": "ip"},               // 服务器IP
  "updateTimestamp": {"type": "long"}   // 更新时间戳(毫秒)
}
```

---

## 4. content_pv_log (召回服务日志)

**索引别名**: `content_pv_log`  
**分片数**: 128分片

**用途**: 存储recall-basic-engine的召回结果和曝光去重信息

**核心字段**:
```json
{
  "trace_id": {"type": "keyword"},      // 链路追踪ID
  "request_id": {"type": "keyword"},    // 请求ID
  "bizId": {"type": "keyword"},         // 业务ID
  "pin": {"type": "keyword"},           // 用户ID
  "md5Pin": {"type": "keyword"},        // 用户ID的MD5
  "uuid": {"type": "keyword"},          // 设备ID
  "dt": {"type": "keyword"},            // 日期
  "timestamp": {"type": "long"},        // 时间戳(毫秒)
  
  "recall_result": {"type": "keyword"}, // 召回的SKU列表
  "group": {"type": "keyword"},         // 召回组
  "app": {"type": "keyword"},           // 应用名称(recall-basic-engine)
  "env": {"type": "keyword"},           // 环境(prod)
  
  "request_log": {                      // 请求日志(嵌套类型)
    "type": "nested",
    "properties": {
      "pin": {"type": "keyword"},
      "requestId": {"type": "keyword"},
      "bizId": {"type": "keyword"},
      "params": {
        "type": "nested",
        "properties": {
          "channel": {"type": "keyword"},
          "pageSize": {"type": "integer"},
          "poolIds": {"type": "keyword"},
          "expids": {"type": "text"}    // AB实验ID
        }
      }
    }
  },
  
  "request param filter info": {        // 请求参数过滤信息
    "type": "nested",
    "properties": {
      "sku": {
        "type": "nested",
        "properties": {
          "commonFilter": {"type": "keyword"},
          "navi_filter_user_history_7_days_expo": {"type": "keyword"}
        }
      },
      "content": {
        "type": "nested",
        "properties": {
          "commonFilter": {"type": "keyword"},
          "filters_ROAM_down_page_expo": {"type": "keyword"}
        }
      }
    }
  }
}
```

**曝光去重filter字段** (动态key):
- `navi_filter_user_history_7_days_expo`: 7天曝光过滤
- `filters_ROAM_navi_fake_expo`: 导航假曝光过滤
- `filters_ROAM_down_page_expo`: 下拉页曝光过滤
- `filters_ROAM_realshow_expo`: 真实展示曝光过滤
- 其他filter字段根据业务场景动态生成

**对应的jimKey字段**:
- `navi_filter_user_history_7_days_expo jimKey`
- `filters_ROAM_navi_fake_expo jimKey`
- `filters_ROMA_down_page_expo jimKey`
- 等等...

---

## 查询示例

### 按trace_id查询全链路日志
```json
// 查询接入层日志
GET content_rec_access_log/_search
{
  "query": {
    "term": {
      "trace_id": "6569173.38209.17800906913213286"
    }
  }
}

// 查询算法层日志
GET content_rec_algo_log/_search
{
  "query": {
    "term": {
      "traceId": "6569173.38209.17800906913213286"
    }
  }
}

// 查询召回层日志
GET content_pv_log/_search
{
  "query": {
    "term": {
      "trace_id": "6569173.38209.17800906913213286"
    }
  }
}
```

### 按requestId查询
```json
GET content_rec_access_log/_search
{
  "query": {
    "term": {
      "requestId": "b9110731-71b4-4f01-a64b-01773ea84935"
    }
  }
}
```

### 按pin查询用户日志
```json
GET content_pv_log/_search
{
  "query": {
    "term": {
      "pin": "jd_TpvyYpaqcWQV"
    }
  },
  "size": 100
}
```

---

## 注意事项

1. **时间字段**: 所有时间戳均为毫秒级long类型
2. **nested类型**: request、response等字段使用nested类型,查询时需要使用nested query
3. **JSON字符串**: request和response字段存储为text类型,需要二次解析
4. **动态字段**: filter相关字段为动态key,无法预先定义mapping
5. **索引按天**: 索引名称带日期后缀,如`content_pv_log-2026-05-30`
6. **分片数差异**: content_pv_log使用128分片,其他索引使用72分片

---

## 接口新特性说明

### 字段映射模式(field_id)

部分接口支持使用`field_id`替代`level_one/level_two`:

```json
{
  "field_id": [
    {"feature_name": "title", "field_id": 7},
    {"feature_name": "brand", "field_id": 21},
    {"feature_name": "category", "field_id": 26}
  ]
}
```

**优势**:
- 更灵活的字段查询
- 支持自定义字段名称
- 可以混合使用不同视图的字段

### 查询优化参数

**query_batch_size**: 控制批量查询大小,默认100
- 大批量查询时可增加此值提升性能
- 小批量查询时可减小此值降低延迟

**enable_server_cache**: 启用服务端缓存
- 默认true,建议开启
- 相同查询会命中缓存,提升响应速度

**use_client**: 使用客户端模式
- 默认false
- 特殊场景下使用

**exp_flag**: 实验标志
- 用于AB实验路由
- 一般留空即可
