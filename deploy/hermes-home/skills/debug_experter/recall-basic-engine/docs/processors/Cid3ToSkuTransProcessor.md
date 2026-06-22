# Cid3ToSkuTransProcessor

## 一句话用途

消费上游 trigger，调用 `TransTriggerDimensionJimDBInvoker` 做 trigger 维度转换，典型用途是把 cid3 类目种子扩展成 SKU 维度 trigger 或中间素材。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL`，继承自 `KKVScanProcessor` |
| 业务阶段 | Trigger 维度转换 / JimDB KKV 派生 |
| 流程位置 | `Trigger -> Cid3ToSkuTransProcessor -> 下游 KKV/merge` |
| 典型上游 | `TriggerFetchProcessor`、`CommonUADSTriggerProcessor`、`ConcatMultiTriggersProcessor` |
| 典型下游 | `KKVScanProcessor`、`ConcatMultiTriggersProcessor`、merge 节点 |
| 作用边界 | 消费 trigger 并查询 JimDB 生成转换后的 `MaterialItems`，不写 `ProcessContext` |

它继承 `KKVScanProcessor`，但 invoker 不是普通 `CommonKKVJimDBInvoker`，而是 `TransTriggerDimensionJimDBInvoker`。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/Cid3ToSkuTransProcessor.java`
- 父类：`KKVScanProcessor`
- Invoker：`TransTriggerDimensionJimDBInvoker`
- 公共规则：[`KKVScanProcessor`](KKVScanProcessor.md)
- 输出类型：`MaterialItems`

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `MaterialItems`；没有匿名依赖时读第 0 个 named dependency。
- 输出：第 0 个匿名 emit 是 `MaterialItems`。
- 读 context：图级 `ProcessContext`，用于动态数据源、key 模板、过滤等。
- 写 context：不写。

多个匿名输入会按 depends 顺序拼成一个 `MaterialItems` 后再查询。

## 当前真正生效的 option 字段

本类复用 `KKVScanProcessor` 的 KKV 字段，重点关注：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | JimDB 数据源 |
| `keyPattern` / `keyPatternParamName` | string | 无 | 请求构造 | 通常使用 trigger 字段拼 key |
| `valuePattern` / `valuePatternParamName` | string | 无 | value 解析 | 转换结果解析 |
| `triggerCountPerKey` | int/string | `-1` | 每 key 截断 | 本类使用静态值，不走动态 paramName |
| `recallSortStrategy` | string | 无 | 截断/排序 | 透传给 invoker |
| `matchCount` | int/string | `-1` | 总截断 | 本类使用静态值，不走动态 paramName |
| `matchName` / `matchPriority` | string/int | `""` / `0` | item 构造 | 写入转换结果 |
| `triggerType` | int/string | `0` | invoker | 额外写到 invoker 的 triggerType |

## 真实执行逻辑

1. 合并所有输入 `MaterialItems`。
2. 从图级 context 获取 `ProcessContext`。
3. 调用父类 `buildInvokerParam()`，再覆盖静态 `triggerCountPerKey`、`matchCount`、`matchName`、`matchPriority` 等字段。
4. 把输入写入 `invokerParam.triggerItems`。
5. 构造 `TransTriggerDimensionJimDBInvoker`。
6. 设置 `type`、`triggerType`、`timeout`、`batchSize`、`bizId`。
7. 执行 JimDB 查询并 emit 返回结果。

## 注意事项 / 已知疑点

- 本类覆盖 `buildInvokerParam()` 后，`triggerCountPerKeyParamName` 和 `matchCountParamName` 的动态覆盖不会再生效。
- 输入类型仍是 trigger 风格的 `MaterialItems`，不是普通 recall item。
- 类名写死 cid3 到 sku 的业务意图，但真正转换规则由 `keyPattern`、`valuePattern` 和 invoker 行为决定。
