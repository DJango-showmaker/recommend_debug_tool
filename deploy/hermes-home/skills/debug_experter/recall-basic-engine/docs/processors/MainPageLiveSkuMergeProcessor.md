# MainPageLiveSkuMergeProcessor

## 一句话用途

面向主会场直播 SKU 场景的专用 merge：先按内容/SKU 维度去重和过滤无效 key，再按内容维度分组、排序、交错输出。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.MERGE` |
| 业务阶段 | 合并 / 召回后收口 |
| 流程位置 | `多路 Recall -> MainPageLiveSkuMergeProcessor -> Adapter` |
| 典型上游 | 直播内容/SKU 召回结果，和可选无效 key 集合 |
| 典型下游 | `RecallResultAdapterProcessor` |
| 作用边界 | 合并、去重、过滤和交错已有 `BasicRecallItem`，不新增 item，不写 context |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/merge/MainPageLiveSkuMergeProcessor.java`
- 父类：`FlowProcessor`
- 输入/输出：`MaterialItems<brBasicRecallItem>`

## 它在整张图里的位置

典型链路：

```text
live_recall_a / live_recall_b + live_sku_invalid_set -> MainPageLiveSkuMergeProcessor -> adapter
```

它和 `BasicRecallCommonPriorityMergeProcessor` 不同，不按 `matchPriority` 分组，而是先做 distinct，再按内容维度组织队列。

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `MaterialItems`。
- 可选 named dependency：`live_sku_invalid_set`，类型是 `Set`。
- 输出：第 0 个 emit 是合并后的 `MaterialItems`。
- 读 context：不读请求上下文。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `needMatchNameList` | string | `false` | 重复信息合并 | `"true"` 时写/合并 `matchNameList` |
| `needKeyList` | string | `false` | 重复信息合并 | `"true"` 时写/合并 `keyList` |
| `mergeMode` | string | 空，等价 `index` | 组内合并 | `index` / `globalSort` / `snake` / `mainpage_snake` |
| `mergeTopN` | int/string | `-1` | 输出截断 | 全局上限 |
| `mergeDimension` | string | 无 | 内容分组 | 当前只支持 `contentId` |
| `mergeDimensionTopN` | int/string | `-1` | 分组内截断 | 每个内容维度最多保留多少条 |
| `distinctDimension` | string | 无 | 去重 | `sku` 或 `content` |
| `distinctSortStrategy` | string | 无 | 去重保留 | 当前只支持 `rank` |

## 真实执行逻辑

1. `dataSetUp()` 声明所有匿名输入为 `MaterialItems`。
2. 如果存在 named dependency `live_sku_invalid_set`，声明为 `Set`。
3. `afterInitProcessorConfig()` 读取 merge 配置。
4. `doProcess()` 调用专用 merge。
5. 统计所有输入 item 数。
6. 读取 `live_sku_invalid_set`，把命中的 `recallItemKey` 过滤掉。
7. 按 `distinctDimension` 去重：
   - `sku`：用 `subItemId`。
   - `content`：用 `recallItemId`。
8. 重复时如果 `distinctSortStrategy=rank`，保留 `matchScore` 更高的 item，并合并调试信息。
9. 按 `mergeDimension=contentId` 将 item 按 `recallItemId` 分组。
10. 每组内部按 `matchScore` 降序。
11. 如果配置 `mergeDimensionTopN`，每组先局部截断。
12. 按 `mergeMode` 生成最终序列。
13. 按 `mergeTopN` 截断。
14. 输出 `MaterialItems.fromBasicRecallItems()`。

## mergeMode

| mergeMode | 行为 |
| --- | --- |
| 空 / `index` | 每个内容分组整体进入结果，组内已按分数排序 |
| `globalSort` | 从分组队列取出后按全局顺序追加，达到 `mergeTopN` 停止 |
| `snake` | 先按 `matchName` 重新分组，并按上游路顺序轮询 |
| `mainpage_snake` | 直接按内容分组队列轮询 |

## 注意事项 / 已知疑点

- `mergeDimension` 当前只支持 `contentId`，其他值会抛异常。
- `distinctSortStrategy` 当前只支持 `rank`，其他值会抛异常。
- priority queue 比较器中右侧分数使用了左侧 row index：`v2.getValue().getKey().get(v1.getValue().getValue())`，这可能是实现疑点。
- `mergeTopN` 不走 `RecallParamUtils.getMergeTopN()`，当前未看到请求动态覆盖。

## 最小可用示例

```json
{
  "id": "main_page_live_sku_merge",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.merge.MainPageLiveSkuMergeProcessor",
  "option": {
    "mergeMode": "mainpage_snake",
    "mergeTopN": "100",
    "mergeDimension": "contentId",
    "mergeDimensionTopN": "3",
    "distinctDimension": "sku",
    "distinctSortStrategy": "rank",
    "needMatchNameList": "true",
    "needKeyList": "true"
  },
  "depends": [
    { "to": "live_recall_a" },
    { "to": "live_recall_b" },
    { "name": "live_sku_invalid_set", "to": "live_sku_invalid_set" }
  ],
  "emits": [{ "to": "merged_live_items" }]
}
```
