# BasicRecallItem2TriggerItemProcessor

## 一句话用途

把已有 `BasicRecallItem` 补成可被下游当 trigger 使用的 `SimpleDoc`：在原 doc 上写入 `brTriggerItem`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | 结构转换 / 桥接 |
| 流程位置 | `Recall MaterialItems -> BasicRecallItem2TriggerItemProcessor -> Trigger 消费节点` |
| 典型上游 | `KVScanProcessor`、`KKVScanProcessor`、ES/HA3 召回或 merge 中间结果 |
| 典型下游 | `KKVScanProcessor` 或其他读取 `brTriggerItem` 的节点 |
| 作用边界 | 在已有 doc 上补 `TriggerItem`，不请求外部服务，不新增召回 item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/BasicRecallItem2TriggerItemProcessor.java`
- 父类：`FlowProcessor`
- 输入/输出：`MaterialItems`

## 它在整张图里的位置

典型链路：

```text
BasicRecallItem MaterialItems -> BasicRecallItem2TriggerItemProcessor -> KKVScanProcessor
```

它适合把一轮召回结果重新作为下一轮扩召回的 trigger。

## 输入 / 输出 / context

- 输入：匿名依赖存在时合并所有匿名 `MaterialItems`；否则读取 named index input 0。
- 输出：第 0 个 emit 是同一批 doc 对象组成的 `MaterialItems`。
- 读 context：不读。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `triggerTypeName` | string | 无 | trigger 构造 | 通过 `TriggerType.getByTriggerName()` 转成 `TriggerType` 后写入 trigger |

类注释中的 `inputType`、`outputType`、`fieldMapping` 字段当前没有被配置读取或消费。

## 真实执行逻辑

1. `doInitProcessorConfig()` 只读取 `triggerTypeName`。
2. `dataSetUp()` 声明第 0 个匿名输入和输出都是 `MaterialItems`。
3. `getInputData()` 合并所有匿名输入；如果没有匿名输入，读取 named index input 0。
4. 遍历每条 `SimpleDoc`。
5. 从 doc 中读取 `brBasicRecallItem`。
6. 新建 `TriggerItem` 并写回 `brTriggerItem`。
7. `triggerKey` 使用 `BasicRecallItem.recallItemId()`。
8. `triggerScore` 优先使用 `valueScore`，为空时使用 `matchScore`。
9. 如果 `triggerTypeName` 能匹配枚举，则写入 `triggerType`。
10. emit 修改后的 `MaterialItems`。

## 注意事项 / 已知疑点

- 当前实现原地修改输入 doc，而不是创建全新的 `SimpleDoc`。
- 如果某条 doc 没有 `brBasicRecallItem`，读取字段后会触发异常并交给 `FlowProcessor` 兜底。
- `triggerTypeName` 必须是 `TriggerType` 的 triggerName，如 `sku`、`cid3`、`author`、`item`；无效值只记录 warn，不影响输出 trigger。
- `jimKey` 没有写入 trigger，代码中相关行被注释。

## 最小可用示例

```json
{
  "id": "recall_item_to_trigger",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.BasicRecallItem2TriggerItemProcessor",
  "option": {
    "triggerTypeName": "sku"
  },
  "depends": [{ "to": "recall_items" }],
  "emits": [{ "to": "sku_triggers" }]
}
```
