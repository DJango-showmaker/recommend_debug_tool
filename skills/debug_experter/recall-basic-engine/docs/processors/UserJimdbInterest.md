# UserJimdbInterest

## 一句话用途

从 JimDB 拉用户长期兴趣 trigger，按分数排序、去重，并给不同段写入优先级。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `process_ctx -> UserJimdbInterest -> UserInterestMerge / KKVScanProcessor` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | `UserInterestMerge`、`ConcatMultiTriggersProcessor`、`KKVScanProcessor` |
| 作用边界 | 从 JimDB 生成 trigger，不写 context，不生成 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/live/UserJimdbInterest.java`
- 父类：`TriggerFetchProcessor`
- Invoker：`CommonJimDBInvoker`
- 输出类型：`MaterialItems<brTriggerItem>`
- 公共规则：[`../invokers/JimDB召回Invoker.md`](../invokers/JimDB召回Invoker.md)

## 它在整张图里的位置

典型链路：

```text
process_ctx -> UserJimdbInterest -> UserInterestMerge -> KKVScanProcessor
```

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems<brTriggerItem>`。
- 读 context：JimDB key 拼接、动态数据源等父类公共能力。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | JimDB 请求 | 数据源 |
| `keyPattern` / `keyPatternParamName` | string | 无 | JimDB 请求 | key 模板 |
| `valuePattern` / `valuePatternParamName` | string | 无 | value 解析 | 解析为 trigger |
| `triggerCount` | int/string | 50 | 输出前 | 大于 0 时覆盖默认总数 50 |
| `multiTriggerCount` | map<string,int> | 无 | priority 分段 | 和 `multiPriority` 一起决定不同段数量 |
| `multiPriority` | map<string,int> | 无 | priority 分段 | 按 priority 从高到低分段写入 `priority` |
| `priority` | int | 0 | trigger 字段 | 默认 priority |
| `matchName` | string | `""` | trigger 字段 | 写入 `triggerName` |
| `behaviorFilterConfig` | object | 无 | 仅解析 | 当前 `doProcess()` 未使用 |

继承自 `TriggerFetchProcessor` 的 shard、timeout、batch、cache 等 JimDB 字段也会生效。

## 真实执行逻辑

1. 父类解析 JimDB trigger 公共字段。
2. 本类读取 `behaviorFilterConfig`、`multiPriority`、`matchName`、`priority`。
3. `triggerCount > 0` 时作为总上限，否则默认 50。
4. 如果同时配置 `multiTriggerCount` 和 `multiPriority`，按 `multiPriority` 值降序构建分段累计数量。
5. 构造 JimDB trigger invoker 并请求。
6. 从返回结果取 `brTriggerItem`。
7. 按 `TriggerItem.compareTo()` 排序。
8. 按 `triggerKey` 去重，并受总上限控制。
9. 根据分段规则写入 `source["priority"]`。
10. 写入 `triggerName=matchName`。
11. 输出一路 `MaterialItems`。

## 注意事项 / 已知疑点

- priority 写入的是 `TriggerItem.source` map 中的 `"priority"`，不是直接 `setFieldValue("priority", ...)`。
- `behaviorFilterConfig` 被解析但当前没有用于过滤。
- 只有 `multiTriggerCount` 和 `multiPriority` 同时存在时才启用分段 priority。

## 最小可用示例

```json
{
  "id": "user_jimdb_interest",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.live.UserJimdbInterest",
  "option": {
    "dataSource": "dataSource/jimDb[cluster6]",
    "keyPattern": "user_interest_{pin}",
    "valuePattern": "brTriggerId|brTriggerScore,",
    "type": "2",
    "triggerCount": "50",
    "matchName": "long_term_interest",
    "priority": 5
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "user_jimdb_interest_trigger" }]
}
```
