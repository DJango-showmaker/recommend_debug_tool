# ContentExpandAttrRecallProcessor

## 一句话用途

消费已有 recall item，用每个 item 的内容 id / poolId 拼 JimDB key，拉回扩展属性或扩展 SKU 结果；典型场景是 liveId 扩展到 `(liveId, skuId)` 列表。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL`，继承自 `KKVScanProcessor` |
| 业务阶段 | 召回后扩展 / JimDB 属性扩召回 |
| 流程位置 | `Recall items -> ContentExpandAttrRecallProcessor -> Merge/Adapter` |
| 典型上游 | `KVScanProcessor`、`KKVScanProcessor`、ES/JSF 召回 |
| 典型下游 | `MainPageLiveSkuMergeProcessor`、`BasicRecallCommonPriorityMergeProcessor`、`RecallResultAdapterProcessor` |
| 作用边界 | 基于已有 `BasicRecallItem` 再查 JimDB 生成扩展 item，不写 `ProcessContext` |

它继承 `KKVScanProcessor`，但 key 占位符来自输入 `BasicRecallItem`，不是来自 `TriggerItem`。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/ContentExpandAttrRecallProcessor.java`
- 父类：`KKVScanProcessor`
- Invoker：`ContentExpandAttrJimDBInvoker`
- 公共规则：[`KKVScanProcessor`](KKVScanProcessor.md)
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `MaterialItems<brBasicRecallItem>`。
- 输出：第 0 个匿名 emit 是 `MaterialItems`。
- 读 context：动态数据源、poolId 兜底、过滤集合等。
- 写 context：不写。

输入为空时会把 `EMPTY_MATERIAL_ITEMS` 传给 invoker，最终通常输出空 `MaterialItems`。

## 当前真正生效的 option 字段

本类复用 KKV 字段，重点差异如下：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | JimDB 数据源 |
| `keyPattern` | string | 无 | 请求构造 | 只支持从 recall item 取 `{contentId}` / poolId |
| `valuePattern` / `valuePatternParamName` | string | 无 | value 解析 | 扩展结果解析 |
| `poolIdKey` | string | `pool_id` | key 构造 | 优先 item.poolId，取不到读 context |
| `triggerCountPerKey` | int/string | `-1` | 每 key 截断 | 本类使用静态值 |
| `recallSortStrategy` | string | 无 | 排序/截断 | 透传给 invoker |
| `matchCount` | int/string | `-1` | 总截断 | 本类使用静态值 |
| `matchName` / `matchPriority` | string/int | `""` / `0` | item 构造 | 写入扩展结果 |
| `rowConfig` | map | 无 | item 构造 | 固定补字段 |
| `transScoreExpr` | string | 无 | 输出前 | 继承 KKV 的分数转写 |

## key 占位符

本类重写了 `initReplaceKeys()`，支持的主要占位符：

| 占位符 | 来源 |
| --- | --- |
| `{contentId}` | 输入 `BasicRecallItem.recallItemId()` |
| `{pool_id}` 或自定义 `poolIdKey` | 优先 `BasicRecallItem.poolId()`，取不到读 `ProcessContext` |

其他占位符当前会记录错误并替换为空字符串。

## 真实执行逻辑

1. 读取第 0 个输入 `MaterialItems`。
2. 从图级 context 获取 `ProcessContext`。
3. 构造 `BasicRecallInvokeParam`，把输入写入 `recallItems`。
4. 为输入 item 初始化 `recallItemSourceMap`。
5. 构造 `ContentExpandAttrJimDBInvoker`。
6. invoker 按每个 recall item 替换 key，占位符主要来自 `recallItemId` 和 `poolId`。
7. 查询 JimDB 并按 `valuePattern` 解析扩展结果。
8. 如有 `transScoreExpr`，输出前重写分数。
9. emit 扩展后的 `MaterialItems`。

## 注意事项 / 已知疑点

- `{contentId}` 对应的是 `recallItemId`，不是 extData 里的同名字段。
- poolId 兜底只支持 context 值为 string，或长度不超过 1 的 list；其他类型会抛异常。
- 本类覆盖 `buildInvokerParam()` 后，`matchCountParamName`、`triggerCountPerKeyParamName` 的动态覆盖不生效。
- 它会生成扩展 item，不是简单原地补字段；如果只想给原 item 补属性，应优先看 `ESItemAttrProcessor` 或 `MultiSourceItemAttrProcessor`。
