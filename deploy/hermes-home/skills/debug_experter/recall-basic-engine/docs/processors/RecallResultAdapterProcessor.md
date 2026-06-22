# RecallResultAdapterProcessor

## 一句话用途

把内部 `BasicRecallItem` 列表转换成最终对外返回的 `RecallItem` 列表，是召回图的出口节点。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.ADAPTOR` |
| 业务阶段 | 出口适配 |
| 流程位置 | `Merge -> RecallResultAdapterProcessor -> basic_recall_result` |
| 典型上游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` 或其他输出 `MaterialItems<brBasicRecallItem>` 的节点 |
| 典型下游 | 图最终输出 `basic_recall_result` |
| 作用边界 | 把内部 `BasicRecallItem` 转最终 `RecallItem`，可做最终截断/字段映射，不再召回或合并多路 |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/RecallResultAdapterProcessor.java`
- 父类：`FlowProcessor`
- 输入：`MaterialItems<brBasicRecallItem>`
- 输出：`List<RecallItem>`
- 上游契约：[`../utils/Merge与Adapter契约.md`](../utils/Merge与Adapter契约.md)

## 它在整张图里的位置

典型链路：

```text
BasicRecallCommonPriorityMergeProcessor -> RecallResultAdapterProcessor -> basic_recall_result
```

默认结果节点通常就是 `basic_recall_result`。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 Merge 输出的 `MaterialItems`。
- 输出：第 0 个 emit 是 `List<RecallItem>`。
- 读 context：读取 `recallCount` 决定最终返回条数；trace/debug 时读取 requestId 等。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `outputAllExtra` | string | `false` | extInfo 构造 | 输出全部 `extData` |
| `outputExtraFields` | list | 无 | extInfo 构造 | 只输出指定 ext 字段 |
| `defaultExtraFields` | map | 无 | extInfo 后处理 | 字段缺失/空时补默认值 |
| `copyIdToExt` | string | 无 | extInfo 构造 | 把 itemId 复制到指定 ext 字段 |
| `copyFields` | map | 无 | extInfo 后处理 | 复制字段，保留原字段 |
| `fieldMapping` | map | 无 | extInfo 后处理 | 字段重命名，移除原字段 |
| `reqKeysExtFields` | list | 无 | reqKeys 构造 | 从 extData 复制到 reqKeys |
| `needNameList` | string | `false` | extInfo 构造 | 输出 `matchNameList` |
| `needKeyList` | string | `false` | extInfo 构造 | 输出 `keyList` |
| `needTriggerInfo` | string | `false` | extInfo 构造 | 从 `keyList[0]` 输出 `triggerKey` |
| `needSearchInfo` | string | `false` | extInfo 构造 | 输出 recall/trigger 调试信息 |
| `needSortBeforeTruncate` | string | `false` | 截断前 | 按 `SimpleDoc.score` 降序再截断 |
| `outputFormatConfig` | map | 空 | 字段转字符串 | 指定字段格式化 |
| `extValueTransforms` | list | 空 | 最后后处理 | trim/replace/prefix/suffix |

此外，它会从请求上下文读取：

| context 字段 | 默认值 | 影响 |
| --- | --- | --- |
| `recallCount` | 输入 item 数量 | 最终返回条数上限 |

## 真实执行逻辑

1. 读取第 0 个匿名依赖 `MaterialItems`。
2. 从 `ProcessContext` 读取 `recallCount`，取不到则使用输入数量。
3. 如 `needSortBeforeTruncate=true`，按 `SimpleDoc.score` 降序排序后取前 N；否则直接取输入前 N。
4. 每条 `BasicRecallItem` 转成 `RecallItem`。
5. 设置 `itemKey`、`itemId`、`score`、`poolId`、`roadGroupName`、`deliverMode`、`dimension`。
6. 构造 `reqKeys`，默认包含 `pool_id`。
7. 构造基础 `extInfo`。
8. 按配置补充/筛选 `extData`。
9. 依次执行 `fieldMapping`、`copyFields`、`defaultExtraFields`、`extValueTransforms`。
10. emit `List<RecallItem>`。

## 默认输出

### RecallItem 主字段

| 字段 | 来源 |
| --- | --- |
| `itemKey` | `BasicRecallItem.recallItemKey()` |
| `itemId` | `BasicRecallItem.recallItemId()` |
| `score` | `BasicRecallItem.matchScore()` |
| `poolId` | `BasicRecallItem.poolId()` |
| `roadGroupName` | `BasicRecallItem.matchName()` |
| `deliverMode` | `extData.deliverMode`，取不到为 0 |
| `dimension` | `brDimension` 字段；取不到用 `type` 对应枚举名 |

### reqKeys

默认包含：

- `pool_id`

如果配置 `reqKeysExtFields`，会把对应 `extData` 字段也放进去。

### extInfo

默认包含：

- `authorId`
- `sku`
- `contentId`

即使 `outputAllExtra=false`，这些基础字段也会输出。

## needTriggerInfo 和 needSearchInfo

`needTriggerInfo=true` 当前只是：

```text
if keyList not empty:
  extInfo.triggerKey = keyList[0]
```

它不读取 `TriggerItem` 详情。要让它有值，通常需要上游 Merge 开启 `needKeyList` 或 trace debug。

`needSearchInfo=true` 会输出更完整的信息：

- `recallJimKey`
- `triggerId`
- `triggerType`
- `triggerScore`
- `triggerJimKey`
- `valueScore`

这些依赖上游 recall item 是否携带 `triggerItem`。

## outputFormatConfig

`outputFormatConfig` 的 key 是 ext 字段名，value 是格式名。

当前支持：

- 普通 `OutputValueFormat.from(value)` 支持的格式。
- `enum:类型名`，会走 `OutputValueFormat.ENUM`。

格式化发生在字段转字符串阶段，早于 fieldMapping/copy/default/transform。

## extValueTransforms

每条规则形如：

```json
{
  "field": "imgUrl",
  "op": "trim"
}
```

支持：

- `trim`
- `replace`，使用 `from` / `to`
- `prefix`，使用 `value`
- `suffix`，使用 `value`

它在最后执行。

## 注意事项 / 已知疑点

- `recallCount` 会在 Adapter 阶段再次截断，可能小于上游 `mergeTopN`。
- `needTriggerInfo` 不是 trigger 详情，只是 `keyList[0]`。
- `needNameList` / `needKeyList` 依赖上游 Merge 是否准备了列表。
- `fieldMapping` 会移除原字段；`copyFields` 会保留原字段。

## 最小可用示例

```json
{
  "id": "adaptor",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.RecallResultAdapterProcessor",
  "option": {
    "outputAllExtra": "true",
    "needTriggerInfo": "true",
    "copyIdToExt": "vid",
    "copyFields": {
      "sku": "skuId"
    },
    "reqKeysExtFields": ["cid3", "joy_video_pool_id"]
  },
  "depends": [{ "to": "merge_result" }],
  "emits": [{ "to": "basic_recall_result" }]
}
```
