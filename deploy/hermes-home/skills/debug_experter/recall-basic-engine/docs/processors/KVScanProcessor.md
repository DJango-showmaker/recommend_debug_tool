# KVScanProcessor

## 一句话用途

按固定 key 或请求上下文拼出的 key 直接从 JimDB 拉 recall item，再做过滤、去重、排序和总截断。

它不依赖上游 trigger。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / JimDB KV 召回 |
| 流程位置 | `process_ctx / context准备节点 -> KVScanProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、曝光/负反馈等 context 准备节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` |
| 作用边界 | 按固定或动态 key 生成新的 `BasicRecallItem`，不消费 trigger，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/KVScanProcessor.java`
- 父类：`DefaultJimDBRecallProcessor`
- Invoker：`CommonKVJimDBInvoker`
- 公共规则：[`../invokers/JimDB召回Invoker.md`](../invokers/JimDB召回Invoker.md)
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 它在整张图里的位置

典型链路：

```text
process_ctx / context准备节点 -> KVScanProcessor -> Merge
```

适合默认列表、热榜、固定池子召回、按请求字段拼单个 key 的召回路。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`，其中每个 `SimpleDoc` 内部带 `brBasicRecallItem`。
- 读 context：拼 key、动态 `matchCount`、动态数据源、过滤集合。
- 写 context：不写。

如果 depends 中额外挂曝光或负反馈节点，通常是为了保证这些节点先把过滤集合写入 `ProcessContext`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | JimDB 数据源，可动态覆盖 |
| `keyPattern` / `keyPatternParamName` | string | 无 | 请求构造 | JimDB key 模板 |
| `valuePattern` / `valuePatternParamName` | string | 无 | value 解析 | 把 JimDB value 转成 item |
| `jimValueType` | string | 默认 string | 读取 JimDB | 支持 string/hash；zset 公共路径未实现 |
| `type` | string/int | `0` | item 构造 | 写入 `BasicRecallItem.type` |
| `timeout` | string/int | `0` | JimDB 请求 | 请求超时 |
| `batchSize` | string/int | `-1` | JimDB 请求 | 分批大小 |
| `shardNum` | string/int | `0` | key 扩展 | 自动拼 shard 后缀 |
| `randomShardNum` | string/int | `0` | key 扩展 | 随机抽 shard |
| `matchName` | string | `""` | item 构造 | 召回路名称 |
| `matchPriority` | string/int | `0` | item 构造 | Merge 优先级 |
| `matchCount` / `matchCountParamName` | string/int | `-1` | `responseProcess()` | 整路总截断 |
| `recallSortStrategy` | string | 无 | 截断前 | `rank` 排序，`random` 打乱 |
| `sortDirection` | string | 无 | rank 排序 | `asc` / `desc` |
| `filterByContent` | boolean | `true` | `ExposureUtils.filter()` | 内容维度过滤 |
| `filterBySku` | boolean | `true` | `ExposureUtils.filter()` | SKU 维度过滤 |
| `filterByAuthor` | boolean | `false` | `ExposureUtils.filter()` | 作者维度过滤 |
| `filterContextData` | string/bool | `true` | 过滤读取 | 是否读 context 过滤集合 |
| `filterExtFields` | map | 无 | `ExposureUtils.filter()` | 额外维度过滤 |
| `extraFields` | list | 无 | item extData | 指定透出字段 |
| `outputDefaultExtraFields` | string | `false` | item extData | 输出默认字段 |
| `rowConfig` | map | 无 | item extData | 每条 item 固定补字段 |
| `poolIdKey` | string | `pool_id` | poolId 补齐 | 指定 poolId 来源 |
| `IgnoreFormatMissingValue` | string | `false` | value 解析 | 字段缺失时是否容忍 |

## 真实执行逻辑

1. 读取 `ProcessContext`。
2. 父类根据 `keyPattern` 初始化占位符替换器。
3. `KVScanProcessor.buildInvokerParam()` 写入排序、截断、match 信息。
4. 构造 `CommonKVJimDBInvoker`。
5. invoker 拼 key，按 shard/batch 查询 JimDB。
6. 按 `valuePattern` 转成 `BasicRecallItem`。
7. 调用 `ExposureUtils.filter()`。
8. 汇总后去重。
9. 按 `recallSortStrategy` 和 `matchCount` 做总截断。
10. 输出 `MaterialItems`。

## 排序和截断

- `recallSortStrategy=random`：汇总后先 shuffle，再按 `matchCount` 截断。
- `recallSortStrategy=rank`：如果需要截断，按 `matchScore` 排序；`sortDirection=asc` 低分在前，`desc` 高分在前，未配默认高分在前。
- 未配置排序策略：保持 JimDB/key 汇总顺序再截断。

`matchCount` 是整路总上限，不是每个 shard 的上限。

## 过滤默认值

默认不是全关：

- `filterByContent=true`
- `filterBySku=true`
- `filterByAuthor=false`
- `filterContextData=true`

过滤集合来源见 [`../utils/过滤模型说明.md`](../utils/过滤模型说明.md)。

## 注意事项 / 已知疑点

- `shardNum` 只扩 key，不改变 `matchCount` 语义。
- key 占位符缺失通常会变成空字符串。
- `jimValueType=zset` 在公共 `CommonJimDBInvoker` 中未实现。

## 最小可用示例

```json
{
  "id": "bottomguide_default_recall_data_joy",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.KVScanProcessor",
  "option": {
    "dataSource": "dataSource/jimDb[cluster23452]",
    "keyPattern": "recall_default_bottomguide_{joy_video_pool_id}_video",
    "valuePattern": "brItemId:brValueScore,brAuthorId,cid3,sku,tag,title,imgUrl,contentType;",
    "type": "2",
    "timeout": 45,
    "matchCount": "400",
    "matchName": "bottomguide_default_recall_data_joy",
    "shardNum": 2,
    "rowConfig": { "deliverMode": 2 },
    "extraFields": ["cid3", "sku", "tag", "title", "imgUrl", "contentType", "joy_video_pool_id"],
    "filterByAuthor": true,
    "filterByContent": true,
    "filterBySku": true,
    "filterExtFields": { "sku": "sku" }
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "bottomguide_default_recall_data_joy_item" }]
}
```
