# TransformItemAttrProcessor

## 一句话用途

对已有 `BasicRecallItem` 执行 MVEL 表达式计算，把结果写回 `matchScore` 或 `extData` 字段。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | 召回后富化 / 字段转写 |
| 流程位置 | `Recall / Merge 中间结果 -> TransformItemAttrProcessor -> 后续 Merge / Adapter` |
| 典型上游 | 输出 `MaterialItems<brBasicRecallItem>` 的召回或富化节点 |
| 典型下游 | Merge、Adapter 或继续消费 `BasicRecallItem.extData` 的节点 |
| 作用边界 | 原地修改已有 item 字段，不新增 item，不请求外部服务，不写 context |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/TransformItemAttrProcessor.java`
- 父类：`FlowProcessor`
- 表达式引擎：MVEL
- 输入/输出：`MaterialItems<brBasicRecallItem>`

## 它在整张图里的位置

典型链路：

```text
recall_items -> TransformItemAttrProcessor -> merge / adapter
```

这个节点适合做轻量计算字段，例如根据 item 字段、请求上下文或已有分数派生新的 ext 字段。

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `MaterialItems`。
- 输出：所有匿名 emit 都声明为 `MaterialItems`。
- 输入数必须等于输出数，否则 `dataSetUp()` 直接抛异常。
- 读 context：读取图级 `ProcessContext` 并放入 MVEL context。
- 写 context：不写。

## 当前真正生效的 option 字段

option 本身是 `目标字段 -> MVEL 表达式` 的 map：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `matchScore` | string | 无 | item 转写 | 表达式结果会经 `NumberUtils.parseDouble()` 写入 `BasicRecallItem.matchScore` |
| 任意其他 key | string | 无 | item 转写 | 表达式结果写入 `BasicRecallItem.extData[key]` |

表达式可使用的核心变量：

- `item`：当前 `BasicRecallItem`。
- `ProcessContext` 中由 `MvelHelper.createMvelContext()` 暴露的上下文字段。

## 真实执行逻辑

1. `dataSetUp()` 校验匿名输入数量等于匿名输出数量。
2. `doInitProcessorConfig()` 把 option 的每个 value 编译成 MVEL 表达式。
3. `doProcess()` 读取图级 `ProcessContext`。
4. 按输入下标逐路读取 `MaterialItems`。
5. 对每条 doc 取 `brBasicRecallItem`，构造 MVEL context。
6. 遍历每个目标字段表达式。
7. key 为 `matchScore` 时，表达式结果转 double 后写入 item `matchScore`。
8. 其他 key 写入 `item.extData()`。
9. 每路输入原地修改后按相同下标 emit。

## 注意事项 / 已知疑点

- 输入和输出数量必须完全相等。
- 当前实现假设每条 doc 都有 `brBasicRecallItem`，且 `item.extData()` 非空。
- 表达式执行异常没有在本类内捕获，会交由 `FlowProcessor` 兜底。
- 这个节点不会更新 `valueScore`；只有 key 精确等于 `matchScore` 时写强类型分数字段。

## 最小可用示例

```json
{
  "id": "transform_item_attr",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.TransformItemAttrProcessor",
  "option": {
    "matchScore": "item.matchScore() * 0.8",
    "scoreBucket": "item.matchScore() > 10 ? 'high' : 'low'"
  },
  "depends": [{ "to": "recall_items" }],
  "emits": [{ "to": "transformed_recall_items" }]
}
```
