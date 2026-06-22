# ContextTriggerExtractProcessor

## 一句话用途

从 `ProcessContext` 指定 key 中抽取 trigger 信息，转成 `MaterialItems<brTriggerItem>` 输出。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `process_ctx -> ContextTriggerExtractProcessor -> KKVScanProcessor / trigger merge` |
| 典型上游 | `RequestAnalysisProcessor` 或提前写入 trigger context 的节点 |
| 典型下游 | `ConcatMultiTriggersProcessor`、`UserInterestMerge`、`KKVScanProcessor` |
| 作用边界 | 只从 context 抽取 trigger，不请求外部服务，不生成 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/ContextTriggerExtractProcessor.java`
- 工具：`TriggerUtils`
- 父类：`FlowProcessor`
- 输出类型：`MaterialItems<brTriggerItem>`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> ContextTriggerExtractProcessor -> KKVScanProcessor
```

适合把请求或上游 context 中已经准备好的 trigger 字符串/list 转成标准 trigger 输出。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`，每条 doc 内有 `brTriggerItem`。
- 读 context：`triggerName` 指定的 context/request key。
- 写 context：`contextData[outputName] -> List<SimpleDoc>`，也就是输出 items 的 `data()`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `triggerName` | string | 必填 | context 读取 | 指定从 `ProcessContext` 读取哪个 key |
| `triggerCount` | int/string | `-1` | 输出前 | `>0` 时截断 trigger 数 |
| `outputName` | string | `trigger` | context 写入 | 将输出 `items.data()` 同步写入的 context key |

## 真实执行逻辑

1. `doInitProcessorConfig()` 读取 `triggerName`，为空直接抛异常。
2. 读取 `triggerCount` 和 `outputName`。
3. `doProcess()` 读取第 0 个 `ProcessContext`。
4. 调用 `TriggerUtils.parseContextTrigger(triggerName, processContext)`。
5. 空结果输出空 `MaterialItems`。
6. `triggerCount > 0` 时使用 `subList(0, triggerCount)` 截断。
7. `MaterialItems.fromTriggerItems()` 包装输出。
8. 同步写入 `contextData[outputName]`。
9. emit `MaterialItems`。

## context trigger 解析规则

`TriggerUtils.parseContextTrigger()` 当前先尝试读取 context value：

- 如果 value 是 `List` 且第一个元素是 `SimpleDoc`，会尝试从每条 doc 的 `"triggeritem"` 字段取 trigger。
- 否则回退到字符串解析：分号分隔多条 trigger，每条用逗号拆为 `triggerKey,triggerScore,triggerName,triggerType`。

## 注意事项 / 已知疑点

- `triggerName` 是必填项，缺失会在初始化阶段失败。
- `TriggerUtils` 从 `SimpleDoc` 读取的是字符串 key `"triggeritem"`，不是显式 `brTriggerItem` 枚举名；如果 context 中放的是标准 `MaterialItems.data()`，需要实测字段名是否能命中。
- `outputName` 写入的是 `List<SimpleDoc>`，不是 `MaterialItems`。

## 最小可用示例

```json
{
  "id": "context_trigger_extract",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.ContextTriggerExtractProcessor",
  "option": {
    "triggerName": "sku_trigger_param",
    "triggerCount": 50,
    "outputName": "sku_triggers"
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "sku_triggers" }]
}
```
