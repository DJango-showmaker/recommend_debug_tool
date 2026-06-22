# SimpleDocConverterProcessor

## 一句话用途

把 `brBasicRecallItem` 或 `brTriggerItem` 内部对象展开成普通 `SimpleDoc` 字段，输出新的 `MaterialItems`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | 结构转换 / 转写 |
| 流程位置 | `MaterialItems<brBasicRecallItem/brTriggerItem> -> SimpleDocConverterProcessor -> MaterialItems<SimpleDoc>` |
| 典型上游 | trigger / recall / merge 中间结果 |
| 典型下游 | 需要读取普通 `SimpleDoc` 顶层字段的节点 |
| 作用边界 | 只做对象展开，不请求外部服务，不写 context |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/SimpleDocConverterProcessor.java`
- 父类：`FlowProcessor`
- 输入/输出：`MaterialItems`

## 它在整张图里的位置

典型链路：

```text
MaterialItems<brBasicRecallItem> -> SimpleDocConverterProcessor -> MaterialItems<SimpleDoc>
```

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `MaterialItems`。
- 输出：第 0 个 emit 是转换后的 `MaterialItems`。
- 读 context：不读。
- 写 context：不写。

## 当前真正生效的 option 字段

当前实现没有读取业务 option。类中的 `fieldMapping`、`inputType`、`outputType` 字段没有在当前代码路径中赋值或消费。

## 真实执行逻辑

1. `dataSetUp()` 声明第 0 个输入、输出都是 `MaterialItems`。
2. `doProcess()` 读取第 0 个输入。
3. 输入为 null 时 emit null，count 为 0。
4. 遍历输入 `data()`。
5. 如果 doc 中有 `brBasicRecallItem`，调用 `BasicRecallItem.convertToSimpleDoc()`。
6. 否则如果 doc 中有 `brTriggerItem`，调用 `TriggerItem.convertToSimpleDoc()`。
7. 两者都没有时丢弃该 doc。
8. 输出新 `MaterialItems`。

## 注意事项

- 这是新建输出 doc，不是原地修改。
- 同一 doc 同时有 `brBasicRecallItem` 和 `brTriggerItem` 时，优先按 `BasicRecallItem` 转换。
- 没有内置对象的 doc 会被过滤掉。

## 最小可用示例

```json
{
  "id": "simple_doc_converter",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.SimpleDocConverterProcessor",
  "option": {},
  "depends": [{ "to": "recall_items" }],
  "emits": [{ "to": "simple_docs" }]
}
```
