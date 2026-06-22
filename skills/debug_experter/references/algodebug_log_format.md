# algoDebugLog 算法Debug日志格式

## 查询参数

### 用 requestId 查询
```json
{
  "requestId": "7530fade-2593-4b49-9741-1db118ec6ab4",
  "size": 10000
}
```

### 用 traceId 查询
```json
{
  "traceId": "8764193.78725.17801571003967906",
  "size": 10000
}
```

**注意**:
- 一个 requestId 可能返回**大量**记录（可达 10000 条上限）
- 建议同时用 requestId 和 traceId 查询，合并去重后按时间排序

## 字段说明

### 顶层字段

| 字段 | 类型 | 说明 |
|------|------|------|
| resultList | array | Debug日志记录列表 |

### 每条记录的字段

| 字段 | 类型 | 说明 |
|------|------|------|
| dt | string | 日期 |
| traceId | string | Trace ID |
| logTimestamp | number | 日志时间戳（毫秒） |
| pin | string | 用户ID |
| requestId | string | 请求ID |
| host | string | 主机IP |
| updateTimestamp | number | 更新时间戳 |
| logText | string | 完整日志文本 |

### logText 格式

日志文本格式为：
```
{时间戳}|{日志级别}|{版本}|{traceId}/{requestId}||{服务名}|{环境}|{标签}|{业务}|{IP}||{线程池}|{线程}|||...|{类名} - {日志内容}
```

示例：
```
2026-05-31 00:05:00.434|DEBUG|V2|8764193.78725.17801571003967906/7530fade||content-hybrid-search|pro|HT|live-tab-tag|11.54.82.186||544|[pool-21-thread-25]|0|...|com.jd.gie.content.search.tracer.InnerLogUtil - 日志内容
```

## 合并查询结果

```bash
# 分别查询
curl ... -d '{"requestId": "xxx", "size": 10000}' > /tmp/debug_requestId.json
curl ... -d '{"traceId": "xxx", "size": 10000}' > /tmp/debug_traceId.json

# 合并去重并按 logTimestamp 排序
node -e "
const d1 = JSON.parse(require('fs').readFileSync('/tmp/debug_requestId.json','utf8'));
const d2 = JSON.parse(require('fs').readFileSync('/tmp/debug_traceId.json','utf8'));
const map = new Map();
for (const item of [...d1.resultList, ...d2.resultList]) {
  const key = item.logTimestamp + '_' + item.logText?.substring(0, 50);
  if (!map.has(key)) map.set(key, item);
}
const merged = Array.from(map.values()).sort((a, b) => a.logTimestamp - b.logTimestamp);
console.log('Merged count:', merged.length);
"
```

## 注意事项

- `size: 10000` 是最大返回限制，实际可能返回大量记录
- `logText` 为完整日志文本，包含时间戳、日志级别、服务名、线程、类名等信息
- 建议合并 requestId 和 traceId 的查询结果，去重后按 `logTimestamp` 排序
- 日志级别包括 DEBUG、INFO、WARN、ERROR 等

## 示例

```json
{
  "resultList": [{
    "dt": "2026-05-31",
    "traceId": "8764193.78725.17801571003967906",
    "logTimestamp": 1780157100434,
    "pin": "jdjr",
    "requestId": "7530fade-2593-4b49-9741-1db118ec6ab4",
    "host": "11.54.82.186",
    "updateTimestamp": 1780157100434,
    "logText": "2026-05-31 00:05:00.434|DEBUG|V2|8764193.78725.17801571003967906/7530fade||content-hybrid-search|pro|..."
  }]
}
```
