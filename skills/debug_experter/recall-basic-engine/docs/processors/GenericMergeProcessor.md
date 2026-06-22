# GenericMergeProcessor

## 一句话用途

把多路 `BasicRecallItem` 聚合后，按可配置策略链执行去重、过滤、排序、配额和最终截断。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.MERGE` |
| 业务阶段 | 合并 / 召回后收口 |
| 流程位置 | `多路 Recall -> GenericMergeProcessor -> Adapter` |
| 典型上游 | `KVScanProcessor`、`KKVScanProcessor`、ES/HA3/JSF/业务召回节点 |
| 典型下游 | `RecallResultAdapterProcessor` |
| 作用边界 | 合并已有 `BasicRecallItem`，不请求外部服务，不写 context |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/merge/GenericMergeProcessor.java`
- 策略目录：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/merge/generic/strategy`
- 输入/输出：`MaterialItems<brBasicRecallItem>`
- 策略说明：[`../merger_strategy_guide.md`](../merger_strategy_guide.md)

## 它在整张图里的位置

典型链路：

```text
recall_a / recall_b / recall_c -> GenericMergeProcessor -> RecallResultAdapterProcessor
```

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `MaterialItems`。
- 输出：第 0 个 emit 是合并后的 `MaterialItems`。
- 读 context：动态策略覆盖 `mergerStrategyConfig`、动态 `mergeTopN`。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `mergeTopN` | int/string | `-1` | 最终截断 | 全局输出上限；请求中同名字段可动态覆盖 |
| `mergerStrategyConfig.deduplication` | list | 无 | 策略链 | 去重策略列表 |
| `mergerStrategyConfig.filter` | list | 无 | 策略链 | 过滤策略列表 |
| `mergerStrategyConfig.sort` | list | 无 | 策略链 | 排序策略列表 |
| `mergerStrategyConfig.quota` | list | 无 | 策略链 | 配额策略列表 |

如果没有配置策略，默认策略是：

```text
CommonDeduplicationStrategy -> CommonSortStrategy
```

## 策略执行顺序

固定按 `StrategyType.values()` 顺序执行，当前等价于：

```text
DEDUPLICATION -> FILTER -> SORT -> QUOTA
```

每个类型下可以配置多个策略，按配置列表顺序执行。

## 真实执行逻辑

1. `afterInitProcessorConfig()` 保存原始 option。
2. 解析 `mergeTopN`。
3. 解析 `mergerStrategyConfig` 下的四类策略。
4. `doProcess()` 初始化默认策略。
5. 聚合所有匿名依赖中的 `brBasicRecallItem`。
6. 从 `ProcessContext` 尝试读取请求级 `mergerStrategyConfig` 覆盖。
7. 依次执行策略链。
8. 策略执行异常时降级为默认去重 + 排序。
9. 默认降级也失败时，最终按 `recallItemKey` 简单去重返回。
10. 使用动态或静态 `mergeTopN` 做最终截断。
11. 转回 `MaterialItems` 输出。

## 支持的策略类名

当前 `createStrategy()` 只支持以下名称：

- `CommonDeduplicationStrategy`
- `CommonFilterStrategy`
- `ContextSetFilterStrategy`
- `CommonSortStrategy`
- `CommonQuotaStrategy`
- `DoublePrioritySortStrategy`

## 注意事项 / 已知疑点

- 代码读取的静态和动态策略 key 都是 `mergerStrategyConfig`；[`../merger_strategy_guide.md`](../merger_strategy_guide.md) 中部分旧示例写作 `mergerConfig` / `mergerStrategy`，以当前代码为准。
- 请求级策略覆盖使用 `putAll`，只替换请求中出现的策略类型，不会清空其他静态策略类型。
- 如果某条 `SimpleDoc` 没有 `brBasicRecallItem`，聚合时会跳过。

## 最小可用示例

```json
{
  "id": "generic_merge",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.merge.GenericMergeProcessor",
  "option": {
    "mergeTopN": "100",
    "mergerStrategyConfig": {
      "deduplication": [
        { "CommonDeduplicationStrategy": {} }
      ],
      "sort": [
        { "CommonSortStrategy": { "field": "matchScore", "order": "desc" } }
      ]
    }
  },
  "depends": [
    { "to": "recall_a" },
    { "to": "recall_b" }
  ],
  "emits": [{ "to": "merged_items" }]
}
```
