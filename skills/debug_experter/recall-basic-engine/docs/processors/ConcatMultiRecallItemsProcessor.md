# ConcatMultiRecallItemsProcessor

## 一句话用途

把多路 recall `MaterialItems` 按 depends 顺序拼接成一路输出。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | 结构转换 / 桥接 |
| 流程位置 | `多路 Recall MaterialItems -> ConcatMultiRecallItemsProcessor -> Merge / Adapter` |
| 典型上游 | 多个 recall 或富化节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`RecallResultAdapterProcessor` |
| 作用边界 | 只拼接 `SimpleDoc` 列表，不去重、不排序、不截断、不写 context |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/ConcatMultiRecallItemsProcessor.java`
- 父类：`FlowProcessor`
- 输入/输出：`MaterialItems`

## 它在整张图里的位置

典型链路：

```text
recall_a + recall_b + recall_c -> ConcatMultiRecallItemsProcessor -> merge
```

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `MaterialItems`。
- 输出：第 0 个 emit 是拼接后的 `MaterialItems`。
- 读 context：不读。
- 写 context：不写。

## 当前真正生效的 option 字段

当前实现没有读取业务 option。`config()` 只透传原始 option。

可以写：

```json
"option": {}
```

## 真实执行逻辑

1. `dataSetUp()` 将所有匿名依赖声明为 `MaterialItems`。
2. 如果匿名依赖数量大于 0，先计算所有输入 `data()` 总长度。
3. 按 depends 顺序读取每一路 `MaterialItems`。
4. 非空输入的 `data()` 直接追加到同一个 list。
5. 输出新的 `MaterialItems`。
6. 如果没有匿名依赖，emit `null`，count 为 0。

## 注意事项

- depends 顺序就是输出顺序。
- 不会检查 `SimpleDoc` 内装的是 `brBasicRecallItem` 还是其他字段。
- 如果下游 merge 有去重或优先级规则，拼接顺序可能间接影响结果。

## 最小可用示例

```json
{
  "id": "concat_recall_items",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.ConcatMultiRecallItemsProcessor",
  "option": {},
  "depends": [
    { "to": "recall_a" },
    { "to": "recall_b" }
  ],
  "emits": [{ "to": "concat_recall_items" }]
}
```
