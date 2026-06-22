# RequestAnalysisProcessor

## 一句话用途

把图入口传入的原始 `ProcessContext` 整理成后续 processor 可稳定读取的 `process_ctx`，并补充 trace、md5Pin、过滤参数等上下文。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 过滤数据 / 上下文准备 |
| 流程位置 | `request -> RequestAnalysisProcessor -> 后续所有节点` |
| 典型上游 | 图入口传入的原始 `ProcessContext` |
| 典型下游 | 所有需要标准化 `process_ctx` 的 trigger / recall / merge / adapter 节点 |
| 作用边界 | 重建请求上下文并写辅助字段，不生成 trigger 或 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/RequestAnalysisProcessor.java`
- 父类：`FlowProcessor`
- Config：本类直接字段，无专用 config 类
- 输出类型：`ProcessContext`

## 它在整张图里的位置

典型位置：

```text
request -> RequestAnalysisProcessor -> process_ctx -> 后续所有节点
```

它通常是召回图中第一个业务 processor。

## 输入 / 输出 / context

- 输入：优先读第 0 个 named dependency；没有 named dependency 时读第 0 个匿名依赖。
- 输出：第 0 个 emit 是 `ProcessContext`，常见名为 `process_ctx`。
- 读 context：原始 `ProcessContext.recommendParam`。
- 写 context：会重建 `processContext.request`，并向 `contextData` 写入若干辅助字段。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `multiFilterParamKeys` | map | 无 | `parseExpoParam()` | 从请求参数抽多维过滤集合，写入 `paramFilterContextKey` |
| `transPoolIdParam` | boolean | `null`，等价开启 | `specialProcessParamKey()` | 当 `extend.pool_id` 是 list 时取第一个 |
| `recallAbTestParamName` | string | 无 | `processRecallAbTestParam()` | 从 context 取 map 并合并到 request.ext |

注意：本类重写了 `config()`，没有调用父类 `parseConfig()` 的逻辑；但 `preExecute()` 仍会按 `FlowProcessor` 从 vertex option 解析配置。

## 真实执行逻辑

1. `dataSetUp()` 声明入口依赖和输出都是 `ProcessContext`。
2. `doProcess()` 读取输入 `ProcessContext`。
3. 复制 `recommendParam`。
4. 初始化 PV/BizCounter/Trace 相关上下文。
5. 如果没有 `extend` 且存在 `params`，把 `params` 提升到顶层。
6. 处理 `extend.pool_id` list 取第一个。
7. 把顶层 `history_content` 移入 `extend.history_content`。
8. 用整理后的 map 构造 `ProcessContext.Request`，并把原始 map 放进 request ext。
9. 解析 `history_content` 成 `HistoryContent` 列表。
10. 如果有 pin，写入 `MD5_PIN` 和 contextData 中的 `md5Pin`。
11. 根据 `multiFilterParamKeys` 抽取请求侧过滤集合。
12. 根据 `recallAbTestParamName` 合并实验参数。
13. emit `ProcessContext`。

## 写入的关键字段

### request

`processContext.request` 会由整理后的 recommendParam 构造，后续 `RequestUtils.getProcessContextValue()` 基本都依赖它。

### md5Pin

当请求里有 `pin`：

- `request.ext[MD5_PIN]`
- `contextData["md5Pin"]`

都会写入 md5 后的 pin。

### 多维过滤集合

如果配置：

```json
{
  "multiFilterParamKeys": {
    "content": ["expo_content_ids"],
    "sku": ["expo_sku_ids"]
  }
}
```

会从 `ProcessContext` 读取这些 key，支持字符串逗号分隔或 list，最后写入：

```text
contextData["paramFilterContextKey"] -> Map<dimension, Map<sourceKey, Set<String>>>
```

后续过滤逻辑会把它当成多维过滤来源之一。

## 注意事项 / 已知疑点

- `transPoolIdParam` 只处理 `extend.pool_id` 为 list 的情况，不是通用 pool 转换器。
- `history_content` 会从顶层移到 `extend`，再被解析进 request。
- `multiFilterParamKeys` 只支持 value 为 string 或 list；其他类型会记录错误但不会转换。

## 最小可用示例

```json
{
  "id": "requestProcessor",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.RequestAnalysisProcessor",
  "option": {
    "transPoolIdParam": true
  },
  "depends": [{ "name": "request", "to": "request" }],
  "emits": [{ "to": "process_ctx" }]
}
```
