# KKVScanProcessor

## 一句话用途

吃上游 trigger，按 trigger 动态拼 JimDB key，拉回 recall item，再做过滤、每 key 局部截断和整路总截断。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / JimDB KKV 扩召回 |
| 流程位置 | `Trigger -> KKVScanProcessor -> Merge` |
| 典型上游 | `TriggerFetchProcessor`、`CommonUADSTriggerProcessor`、`ConcatMultiTriggersProcessor`、`UserInterestMerge` |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` |
| 作用边界 | 消费 trigger 并生成新的 `BasicRecallItem`，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/KKVScanProcessor.java`
- 父类：`TriggerFetchProcessor`、`DefaultGeneralTriggerProcessor`、`DefaultJimDBRecallProcessor`
- Invoker：`CommonKKVJimDBInvoker`
- 公共规则：[`../invokers/JimDB召回Invoker.md`](../invokers/JimDB召回Invoker.md)
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 它在整张图里的位置

典型链路：

```text
TriggerFetchProcessor / CommonUADSTriggerProcessor
  -> ConcatMultiTriggersProcessor
  -> KKVScanProcessor
  -> Merge
```

它的直接输入是 trigger 的 `MaterialItems`，但过滤和动态参数仍会读图级 `ProcessContext`。

## 输入 / 输出 / context

- 输入：一个或多个匿名依赖，类型都是 `MaterialItems<brTriggerItem>`。
- 输出：第 0 个 emit 是 `MaterialItems<brBasicRecallItem>`。
- 读 context：动态数据源、key/value 模板、matchCount、过滤集合、poolId 等。
- 写 context：不写。

多个 trigger 输入会按 depends 顺序合并；这个顺序会影响 key 构造顺序和重复 item 的保留。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | JimDB 数据源 |
| `keyPattern` / `keyPatternParamName` | string | 无 | 请求构造 | 常见包含 `{brTriggerId}` |
| `valuePattern` / `valuePatternParamName` | string | 无 | value 解析 | 解析 recall item |
| `type` | string/int | `0` | item 构造 | 写入 item 类型 |
| `timeout` | string/int | `0` | JimDB 请求 | 请求超时 |
| `batchSize` | string/int | `-1` | JimDB 请求 | 分批大小 |
| `shardNum` | string/int | `0` | key 扩展 | 自动拼 shard |
| `randomShardNum` | string/int | `0` | key 扩展 | 随机抽 shard |
| `matchName` | string | `""` | item 构造 | 召回路名称 |
| `matchPriority` | string/int | `0` | item 构造 | Merge 优先级 |
| `matchCount` / `matchCountParamName` | string/int | `-1` | 汇总后 | 整路总截断 |
| `recallSortStrategy` | string | 无 | 局部/全局截断 | 常见 `rank` |
| `sortDirection` | string | 无 | 全局 rank | `asc`、`desc`、`groupBySumDesc`、`snake` |
| `triggerCountPerKey` / `triggerCountPerKeyParamName` | string/int | `-1` | 每 key 内 | 单 key 局部截断 |
| `triggerCountPerKeySortStrategy` | string | 无 | 每 key 内 | `random` / `rank` |
| `triggerPerKeyDetailConfig` | object | 无 | 每 key 内 | 分段取数，优先于普通每 key 策略 |
| `filterByContent` | boolean | `true` | 过滤 | 内容过滤 |
| `filterBySku` | boolean | `true` | 过滤 | SKU 过滤 |
| `filterByAuthor` | boolean | `false` | 过滤 | 作者过滤 |
| `filterExtFields` | map | 无 | 过滤 | 额外维度过滤 |
| `extraFields` | list | 无 | extData | 透出字段 |
| `rowConfig` | map | 无 | extData | 固定补字段 |
| `poolIdKey` | string | `pool_id` | key/poolId | 指定 poolId 来源 |
| `transScoreExpr` | string | 无 | 输出前 | 用 MVEL 重写 `matchScore` |

## 真实执行逻辑

1. `dataSetUp()` 把所有匿名输入声明为 `MaterialItems`。
2. `getInputData()` 按 depends 顺序合并 trigger。
3. 从图级 context 取 `ProcessContext`。
4. `buildInvokerParam()` 写入 trigger 列表、每 key 截断、整路截断、match 信息。
5. 构造 `CommonKKVJimDBInvoker`。
6. invoker 用 trigger 和 `ProcessContext` 替换 `keyPattern` 占位符。
7. 查询 JimDB 并按 `valuePattern` 解析。
8. 每 key 内构造 item、过滤、局部截断。
9. 汇总所有 key，去重、排序、`matchCount` 总截断。
10. 如有 `transScoreExpr`，最后重写分数。
11. 输出 `MaterialItems`。

## key 占位符

常用来源：

- `{brTriggerId}`：`TriggerItem.triggerKey`。
- `{pool_id}` 或 `poolIdKey`：优先 trigger.poolId，取不到读 `ProcessContext`。
- trigger `generalKeys` 中的字段。
- 其他请求上下文字段。

找不到值时，当前通常替换为空字符串。

## 截断作用域

- `triggerCountPerKey`：每个 JimDB key 内保留多少 item。
- `matchCount`：所有 key 汇总后整路保留多少 item。

这两个字段不能互相替代。

## 过滤默认值

默认：

- `filterByContent=true`
- `filterBySku=true`
- `filterByAuthor=false`
- `filterContextData=true`

因此只要上游写入了过滤集合，这条 recall 路默认就可能过滤。

## 注意事项 / 已知疑点

- 每 key 局部 `rank` 当前走自然排序取前 N，表现偏低分优先，见 [`../utils/代码行为疑点清单.md`](../utils/代码行为疑点清单.md)。
- `ConstantsConfig.KKV_SCORE_USE_TRIGGER_SCORE` 的配置 key 可疑，不作为稳定字段写入表格。
- 多路 trigger 的输入顺序会影响重复 item 的保留。

## 最小可用示例

```json
{
  "id": "navi_sku_to_video",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.KKVScanProcessor",
  "option": {
    "dataSource": "dataSource/jimDb[cluster29941]",
    "keyPattern": "navi_x2v_sku_to_video_title_v2_{pool_id}_{brTriggerId}_video",
    "valuePattern": "brItemId:brValueScore,brAuthorId,cid3,sku,tag,title,imgUrl,iconKey,contentType;",
    "type": "2",
    "timeout": "45",
    "matchCount": "100",
    "matchName": "navi_sku_to_video",
    "extraFields": ["cid3", "sku", "tag", "title", "imgUrl", "iconKey", "contentType", "pool_id"],
    "filterByAuthor": true,
    "filterByContent": true,
    "filterBySku": true,
    "filterExtFields": { "sku": "sku" }
  },
  "depends": [{ "to": "sku-seed-trigger" }],
  "emits": [{ "to": "navi_sku_to_video_item" }]
}
```
