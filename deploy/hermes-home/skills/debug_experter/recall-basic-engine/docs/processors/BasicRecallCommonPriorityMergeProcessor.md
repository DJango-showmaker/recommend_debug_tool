# BasicRecallCommonPriorityMergeProcessor

## 一句话用途

把多路 recall item 按 `matchPriority` 分组，再按配置的 merge 模式去重、交错、排序和截断，输出给 Adapter。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.MERGE` |
| 业务阶段 | 合并 / 召回后收口 |
| 流程位置 | `多路 Recall -> BasicRecallCommonPriorityMergeProcessor -> RecallResultAdapterProcessor` |
| 典型上游 | `KVScanProcessor`、`KKVScanProcessor`、ES/HA3/业务召回节点 |
| 典型下游 | `RecallResultAdapterProcessor` |
| 作用边界 | 合并、去重、排序和截断已有 `BasicRecallItem`，不新增 item，不写 context |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/merge/BasicRecallCommonPriorityMergeProcessor.java`
- 父类：`FlowProcessor`
- 输入/输出：`MaterialItems<brBasicRecallItem>`
- 下游契约：[`../utils/Merge与Adapter契约.md`](../utils/Merge与Adapter契约.md)

## 它在整张图里的位置

典型链路：

```text
KVScanProcessor / KKVScanProcessor / ES / HA3 / 业务召回
  -> BasicRecallCommonPriorityMergeProcessor
  -> RecallResultAdapterProcessor
```

它是当前文档覆盖链路中的主要融合节点。

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `MaterialItems`。
- 输出：第 0 个 emit 是合并后的 `MaterialItems`。
- 读 context：不直接读请求上下文。
- 写 context：不写。

多个输入的顺序会影响 `index` 和 `snake` 模式下同优先级组内的结果。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `mergeMode` | string | 空，等价 `index` | 组内合并 | `index` / `snake` / `globalSort` |
| `mergeTopN` | int/string | `-1` | 全局合并 | 合并后总上限 |
| `priorityMergeConfig` | map<string,int> | 空 | 每优先级组 | 每个 priority 最多新增多少条 |
| `sortDirection` | string | 无 | 排序模式 | `asc` 低分优先；其他默认高分优先 |
| `needMatchNameList` | string | `false` | item 信息合并 | 写入 `matchNameList` |
| `needKeyList` | string | `false` | item 信息合并 | 写入 `keyList` |

本节点不会像 `GenericMergeProcessor` 那样从请求中动态覆盖 `mergeTopN`。

## 真实执行逻辑

1. `dataSetUp()` 将所有匿名依赖声明为 `MaterialItems`。
2. 读取所有非空输入。
3. 每一路输入取第一条 item 的 `matchPriority` 作为整路优先级。
4. 按优先级分组，形成 `Map<priority, List<路>>`。
5. 把组放入 priority queue。
6. 逐组调用 `mergeByPriorityCount()`。
7. 组内按 `mergeMode` 合并。
8. 用 `recallItemKey` 去重。
9. 遇到重复 item 时合并 `matchNameList` / `keyList`。
10. 受 `priorityMergeConfig` 和 `mergeTopN` 控制截断。
11. 输出 `MaterialItems`。

## priority 顺序

代码注释写的是“优先级值越低认为优先级越高”，但当前 priority queue 比较器是：

```java
Integer.compare(rightPriority, leftPriority)
```

按 Java `PriorityQueue` 行为，当前表现是 priority 数值更大的组更早被 poll。

这是和注释相反的高风险点。

## mergeMode

### 空或 `index`

按输入路顺序遍历，每路内部保持原顺序。遇到重复 `recallItemKey` 时保留已存在 item，并按配置补 `matchNameList` / `keyList`。

### `globalSort`

先把同优先级组内所有 item 拉平成一个列表，再按 `matchScore` 排序，然后去重和截断。

重复 item 合并时，如果 priority 一样，会按 `sortDirection` 更新保留 item 的 `matchScore`：

- `asc`：取较小分。
- 其他：取较大分。

### `snake`

同优先级组内多路轮询取数。若 `sortDirection=asc/desc`，会先对每路内部排序，再轮询。

## 去重维度

当前去重 key 是：

```text
BasicRecallItem.recallItemKey()
```

不是 `recallItemId`，也不是 `subItemId` 单独字段。

上游如果把 `subItemId` 拼进 `recallItemKey`，同一内容不同 SKU 会被视为不同 item。

## matchNameList 和 keyList

如果：

- `needMatchNameList=true`
- 或 trace debug 开启

当前 item 的 `matchName` 会追加到 `matchNameList`。

如果：

- `needKeyList=true`
- 或 trace debug 开启

当前 item 的 `jimKey` 会追加到 `keyList`。

Adapter 的 `needNameList`、`needKeyList`、`needTriggerInfo` 都依赖这些字段是否已经由 Merge 准备好。

## 注意事项 / 已知疑点

- 当前 priority 数值更大的组先处理，和代码注释/常见直觉冲突。
- 每一路输入只取第一条 item 的 `matchPriority` 代表整路；如果同一路内部 priority 不一致，后续 item 的 priority 不参与分组。
- `mergeTopN` 是合并后总上限。
- `priorityMergeConfig` 的 key 会从 string parse 成 int。

## 最小可用示例

```json
{
  "id": "merge",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.merge.BasicRecallCommonPriorityMergeProcessor",
  "option": {
    "mergeMode": "snake",
    "mergeTopN": "200",
    "sortDirection": "desc",
    "needMatchNameList": "true",
    "needKeyList": "true",
    "priorityMergeConfig": {
      "10": 80,
      "5": 120
    }
  },
  "depends": [
    { "to": "recall_a_item" },
    { "to": "recall_b_item" }
  ],
  "emits": [{ "to": "merge_result" }]
}
```
