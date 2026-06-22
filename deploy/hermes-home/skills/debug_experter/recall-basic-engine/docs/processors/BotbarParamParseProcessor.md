# BotbarParamParseProcessor

## 一句话用途

解析请求 `extend.chaseKeyWord`，把追词明细和其中的 SKU 列表写入 `ProcessContext`，供后续 JimDB key 占位符或 trigger 节点使用。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 过滤数据 / 上下文准备 |
| 流程位置 | `process_ctx -> BotbarParamParseProcessor -> Trigger / Recall` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | 使用 `{sku_id}` 或读取追词明细的 trigger / recall 节点 |
| 作用边界 | 只解析请求参数并写 context，不请求外部服务，不生成 trigger 或 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/BotbarParamParseProcessor.java`
- 解析模型：`src/main/java/com/jd/gie/content/recall/basic/model/ChaseKeyWordItem.java`
- 父类：`FlowProcessor`
- 输出类型：`ProcessContext`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> BotbarParamParseProcessor -> TriggerFetchProcessor / KVScanProcessor
```

下游依赖它主要是为了读取它写入的 context key。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是同一个 `ProcessContext`。
- 读 context：`processContext.request.extend["chaseKeyWord"]`。
- 写 context：
  - `contextData["chaseKeyWordItems"] -> List<ChaseKeyWordItem>`
  - `contextData["sku_id"] -> List<String>`

`sku_id` 这个 context key 可被后续 JimDB key 占位符 `{sku_id}` 消费。

## 当前真正生效的 option 字段

当前实现没有读取业务 option。`doInitProcessorConfig()` 只调用父类公共配置后返回一个空对象。

可以写：

```json
"option": {}
```

## 真实执行逻辑

1. `dataSetUp()` 声明输入、输出都是 `ProcessContext`。
2. `doProcess()` 读取第 0 个 `ProcessContext`。
3. 从 `request.extend` 读取 `chaseKeyWord`。
4. 调用 `ChaseKeyWordItem.parseList()` 解析追词明细。
5. 调用 `ChaseKeyWordItem.skuIdList()` 提取 skuId 列表。
6. 写入 `chaseKeyWordItems` 和 `sku_id`。
7. emit `ProcessContext`。

## chaseKeyWord 解析规则

代码当前实现是：

```text
chaseKeyWord.split("\\|") -> 每段再 split(",", 3)
```

也就是更接近：

```text
sku1,query1,ts1|sku2,query2,ts2
```

而不是类注释里写的“单条 `sku_id|query|timestamp`，多条逗号分隔”。写配置或排查时应以代码实现为准。

## 注意事项 / 已知疑点

- `extend` 为空时不会报错，会写入空列表。
- 格式不满足三段的记录会被跳过。
- 解析结果不去重，`sku_id` 列表顺序与解析顺序一致。

## 最小可用示例

```json
{
  "id": "botbar_param_parse",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.BotbarParamParseProcessor",
  "option": {},
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "botbar_param_ctx" }]
}
```
