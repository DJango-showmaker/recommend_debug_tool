# TriggerFetchProcessor

## 一句话用途

从 JimDB 拉 trigger 种子列表，把每条 value 转成 `TriggerItem`，输出给 `ConcatMultiTriggersProcessor` 或 `KKVScanProcessor`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `process_ctx -> TriggerFetchProcessor -> ConcatMultiTriggersProcessor / KKVScanProcessor` |
| 典型上游 | `RequestAnalysisProcessor`、曝光/负反馈等 context 准备节点 |
| 典型下游 | `ConcatMultiTriggersProcessor`、`UserInterestMerge`、`KKVScanProcessor` |
| 作用边界 | 生成 `TriggerItem` 种子，不直接生成 `BasicRecallItem`，也不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/TriggerFetchProcessor.java`
- 父类：`DefaultGeneralTriggerProcessor`、`DefaultJimDBRecallProcessor`
- Invoker：`TriggerFetchInvoker`
- 公共规则：[`../invokers/JimDB召回Invoker.md`](../invokers/JimDB召回Invoker.md)
- 输出类型：`MaterialItems<brTriggerItem>`

## 它在整张图里的位置

典型链路：

```text
process_ctx / context准备节点 -> TriggerFetchProcessor -> ConcatMultiTriggersProcessor / KKVScanProcessor
```

它常用于先从用户、设备、池子等上下文里拉一批召回种子，例如 SKU、作者、类目、内容 ID。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`，其中每个 `SimpleDoc` 内部带 `brTriggerItem`。
- 读 context：通过 `keyPattern`、`dataSourceParamName`、`triggerCountParamName` 等读取 `ProcessContext`。
- 写 context：不写。

如果图里让它额外依赖曝光、负反馈等 context 准备节点，通常只是为了顺序保证。当前 processor 自己不会消费这些节点 emit 的 payload。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` | string | 无 | invoker 初始化 | JimDB 数据源 |
| `dataSourceParamName` | string | 无 | `CommonRecallConfig.getDataSource()` | 从 `ProcessContext` 动态覆盖数据源 |
| `keyPattern` | string | 无 | `CommonJimDBInvoker.requestParse()` | 构造 JimDB key |
| `keyPatternParamName` | string | 无 | `DefaultJimDBRecallProcessor.getKeyPattern()` | 动态覆盖 key 模板 |
| `valuePattern` | string | 无 | `DefaultGeneralTriggerProcessor.parseValuePattern()` | 解析 value 为 trigger |
| `valuePatternParamName` | string | 无 | value pattern 初始化 | 动态覆盖 value 模板 |
| `type` | string/int | `0` | invoker `type` | 写入 trigger 的 `type` |
| `timeout` | string/int | `0` | JimDB 请求 | 请求等待时间 |
| `batchSize` | string/int | `-1` | JimDB 请求 | 大于 0 时分批 |
| `shardNum` | string/int | `0` | key 扩展 | 自动查询 `key_0...key_n` |
| `randomShardNum` | string/int | `0` | key 扩展 | 随机抽部分 shard |
| `triggerCount` | string/int | `-1` | `TriggerFetchInvoker.responseProcess()` | trigger 总截断 |
| `triggerCountParamName` | string | 无 | `RecallParamUtils.getParamTriggerCount()` | 从请求动态覆盖 triggerCount |
| `triggerSortStrategy` | string | `index` | trigger 截断前 | `rank` 时按分数排序 |
| `sortDirection` | string | 无 | trigger 排序 | `asc` 低分在前，`desc` 高分在前 |
| `triggerType` | string/int | `0` | trigger 构造 | 写入 `TriggerItem.triggerType` |
| `poolIdKey` | string | `pool_id` | trigger 构造 | 从 key source 中取 poolId |
| `cache` / `cacheConfig` | string/object | `false` | JimDB invoker | 控制请求级缓存 |

## 真实执行逻辑

1. `dataSetUp()` 声明输入 `ProcessContext`，输出 `MaterialItems`。
2. 父类解析 JimDB 公共字段和 trigger 字段。
3. `doProcess()` 读取第 0 个匿名依赖中的 `ProcessContext`。
4. `getTriggerInvoker()` 构造 `TriggerFetchInvoker`。
5. `buildInvokerParam()` 把 `keyPattern`、`valuePattern`、`triggerCount`、`triggerType` 等写进 `BasicRecallInvokeParam`。
6. invoker 生成 JimDB key，执行 mGet/hGetAll。
7. `TriggerFetchInvoker` 把结果转成 `TriggerItem`。
8. 按 `triggerKey` 去重，并按 `triggerCount` 做总截断。
9. 输出 `MaterialItems`。

更细的 key/value、shard、排序截断规则见 [`JimDB召回Invoker`](../invokers/JimDB召回Invoker.md)。

## 输出结构

输出的每条 `SimpleDoc` 中包含：

```text
brTriggerItem -> TriggerItem
```

`TriggerItem` 关键字段：

- `triggerKey`：JimDB value 中的 id。
- `triggerScore`：`brTriggerScore`，没有则为空。
- `triggerType`：来自 `triggerType`。
- `poolId`：来自 `poolIdKey` 对应 source。
- `jimKey`：召回它的 JimDB key。

## 常见组合关系

- 接 `ConcatMultiTriggersProcessor`：多路 trigger 直接按 depends 顺序拼接。
- 接 `KKVScanProcessor`：`triggerKey` 常被下游用于 `{brTriggerId}`。
- 前置曝光/负反馈节点：通常只是顺序依赖，让后续 recall 能读到过滤 context。

## 注意事项 / 已知疑点

- `triggerCount` 是整路 trigger 总截断，不是每个 shard 或每个 key 的上限。
- `multiTriggerCount` 在 `CommonRecallConfig` 里有字段，但当前 `TriggerFetchProcessor` 主路径未看到稳定消费点。
- key 占位符缺失时通常替换为空字符串，可能导致查错 key 但不报错。

## 最小可用示例

```json
{
  "id": "share-celebrity-seed-video-trigger",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.TriggerFetchProcessor",
  "option": {
    "dataSource": "dataSource/jimDb[cluster23452]",
    "keyPattern": "ub_celebrity_{md5Pin}_share_seed_video",
    "valuePattern": "brTriggerId:;",
    "triggerCount": "100",
    "triggerSortStrategy": "index",
    "triggerType": "5",
    "type": "2",
    "timeout": "20"
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "share-celebrity-seed-video-trigger" }]
}
```
