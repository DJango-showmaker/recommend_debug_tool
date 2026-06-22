# ContentExposureJimDBFetchProcessor

## 一句话用途

从 JimDB 拉内容曝光记录，拆成内容曝光集合和作者曝光集合，写入 `ProcessContext` 供后续召回过滤使用。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 过滤数据 / 上下文准备 |
| 流程位置 | `process_ctx -> ContentExposureJimDBFetchProcessor -> Recall` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | 会读取 `contentExpoFilterKey` / `authorExpoFilterKey` 的召回节点 |
| 作用边界 | 从 JimDB 拉曝光过滤集合并写 context，不生成 trigger 或 recall item |

代码上继承 `DefaultJimDBRecallProcessor`，但 `getProcessorType()` 返回 `CONTEXT`，业务上是曝光过滤准备节点。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/ContentExposureJimDBFetchProcessor.java`
- 父类：`DefaultJimDBRecallProcessor`
- Invoker：`CommonJimDBInvoker`
- 公共 JimDB 规则：[`../invokers/JimDB召回Invoker.md`](../invokers/JimDB召回Invoker.md)
- 输出类型：`ProcessContext`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> ContentExposureJimDBFetchProcessor -> recall过滤
```

相比 `CommonExposureJimDBFetchProcessor`，这个节点写的是旧式固定 context key，而不是 `paramFilterContextKey` 多维过滤表。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是同一个 `ProcessContext`。
- 读 context：JimDB key 拼接、动态数据源等公共 JimDB 字段。
- 写 context：
  - `contextData["contentExpoFilterKey"] -> Set<String>`
  - `contextData["authorExpoFilterKey"] -> Set<String>`

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | JimDB 请求 | 数据源 |
| `keyPattern` / `keyPatternParamName` | string | 无 | JimDB 请求 | key 模板 |
| `valuePattern` / `valuePatternParamName` | string | 无 | value 解析 | 需要解析出 `brItemId`、`brExpoTimeStamp`、`brAuthorId` |
| `type` | string/int | `0` | value 解析 | 公共 JimDB 解析类型 |
| `timeout` | string/int | `0` | JimDB 请求 | 请求超时 |
| `batchSize` | string/int | `-1` | JimDB 请求 | 分批大小 |
| `content_filter_latest_gap` | int/string | `-1` | 内容集合过滤 | 大于 0 时只保留最近窗口内曝光内容 |
| `author_filter_latest_gap` | int/string | `-1` | 作者集合过滤 | 设计上控制作者最近窗口；当前实现见疑点 |

## 真实执行逻辑

1. 父类解析 JimDB 公共字段。
2. 本类解析 `content_filter_latest_gap` 和 `author_filter_latest_gap`。
3. `doProcess()` 读取 `ProcessContext`。
4. 构造 `CommonJimDBInvoker` 查询 JimDB。
5. 按 `valuePattern` 解析成 `SimpleDoc`。
6. 从每条结果读取 `brItemId`、`brExpoTimeStamp`、`brAuthorId`，转成 `ExpoItem`。
7. 按 `contentFilterTS` 过滤内容曝光集合。
8. 按作者过滤逻辑生成作者曝光集合。
9. 写入 `contentExpoFilterKey` 和 `authorExpoFilterKey`。
10. emit `ProcessContext`。

## 输出 context 字段

| context key | 值类型 | 来源 |
| --- | --- | --- |
| `contentExpoFilterKey` | `Set<String>` | `brItemId` |
| `authorExpoFilterKey` | `Set<String>` | `brAuthorId` |

这两个 key 会被 `ExposureUtils` 的旧曝光过滤路径读取。

## 注意事项 / 已知疑点

- `author_filter_latest_gap` 解析后设置 `authorFilterTS` 时，代码判断的是 `contentFilterGap > 0`，不是 `authorFilterGap > 0`。
- 生成作者过滤集合时，代码也使用 `contentFilterTS` 做时间判断，而不是 `authorFilterTS`。
- `valuePattern` 如果没有解析出 `brExpoTimeStamp`，`long ts = x.getFieldValue(brExpoTimeStamp)` 可能因 null 拆箱触发异常。
- 本节点不写 `paramFilterContextKey`，和新的多维过滤表不是同一套输出。

## 最小可用示例

```json
{
  "id": "content_exposure_fetch",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.ContentExposureJimDBFetchProcessor",
  "option": {
    "dataSource": "dataSource/jimDb[cluster6]",
    "keyPattern": "content_expo_{uuid}",
    "valuePattern": "brItemId|brExpoTimeStamp|brAuthorId,",
    "type": "2",
    "timeout": "40",
    "content_filter_latest_gap": "86400000",
    "author_filter_latest_gap": "86400000"
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "content_exposure_ctx" }]
}
```
