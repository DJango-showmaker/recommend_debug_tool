# LiveRecallFilterProcessor

## 一句话用途

校验 live 召回结果中的 `(liveId, skuId)` 是否仍在 ES 的直播 SKU 列表里，输出需要过滤掉的 `recallItemKey` 集合。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL`，继承自 `CommonESRecallProcessor` |
| 业务阶段 | 过滤数据 / 召回后校验 |
| 流程位置 | `Recall items -> LiveRecallFilterProcessor -> MainPageLiveSkuFilterProcessor/Merge` |
| 典型上游 | 多路 live recall item |
| 典型下游 | `MainPageLiveSkuFilterProcessor` |
| 作用边界 | 输出无效 `recallItemKey` 的 `Set`，不生成新 item，不写 `ProcessContext` |

代码类型来自父类 `CommonESRecallProcessor` 的 `RECALL`，但业务上是召回后过滤辅助节点。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/LiveRecallFilterProcessor.java`
- 父类：`CommonESRecallProcessor`
- Invoker：`LiveSkuFilterESInvoker`
- 输出类型：`Set<String>`

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `MaterialItems<brBasicRecallItem>`。
- 输出：第 0 个匿名 emit 是 `Set`，元素是无效 item 的 `recallItemKey`。
- 读 context：图级 `ProcessContext`，用于 ES 请求和过滤字段。
- 写 context：不写。

后续通常由 `MainPageLiveSkuFilterProcessor` 读取这个 Set，再从原召回结果中过滤无效 item。

## 当前真正生效的 option 字段

除 ES 公共字段外，本类新增：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `live_sku_filter_switch` | string | `false` | 节点入口 | 不为 `"true"` 时直接输出空 Set |
| `live_id_field_name` | string | 无 | ES filter | ES 中 liveId 字段 |
| `sku_id_list_field_name` | string | 无 | ES 返回解析 | ES 中 SKU 列表字段 |
| `live_status_field_name` | string | 无 | ES 返回解析 | ES 中直播状态字段 |
| `dataSource` | string | 无 | invoker 初始化 | ES 数据源 |
| `indexName` | string | 无 | ES 请求 | 查询 index |
| `cache` / `cacheConfig` | boolean/string | `false` | live sku 查询 | 按 liveId 缓存 ES 返回 |
| `sourceIncludes` / `storeFields` / `fieldMapping` | list/map | 空 | ES 请求/解析 | 查询和解析 SKU 列表所需字段 |

## 真实执行逻辑

1. 如果 `live_sku_filter_switch` 不是 `"true"`，emit 空 Set。
2. 遍历所有输入 `MaterialItems`，从每条 `brBasicRecallItem` 读取：
   - `recallItemId` 作为 liveId。
   - `subItemId` 作为 skuId。
   - `recallItemKey` 用于最终输出。
3. 聚合成 `liveId -> skuSet` 和 `liveId -> itemList`。
4. 批量查询 ES 中这些 liveId 当前对应的 sku 列表。
5. 查询会按 200 个 liveId 分批，并发执行；等待超时固定 50ms。
6. 如果开启 cache，会先按 liveId 查本地 cache，miss 的再查 ES。
7. 把 ES 返回转成 `LiveSkuListBean(liveId, skuList, liveStatus)`。
8. 对每个输入 item，如果它的 `subItemId` 不在 ES 当前 skuList 中，则认为无效。
9. 输出这些无效 item 的 `recallItemKey` Set。

## 注意事项 / 已知疑点

- 输出的是 `Set<String>`，不是 `MaterialItems`；下游必须按这个契约读取。
- 如果某个 liveId 在 ES 中没有 skuList，当前逻辑不会把该 live 下所有输入 item 判无效，而是跳过。
- `liveStatus` 被解析进 bean，但当前过滤逻辑没有使用。
- 并发 ES 查询整体等待 50ms，慢请求会被当作空结果处理。
- `filterInvalidItemKey()` 内部先构造了 `(recallItemKey, matchName)`，最终只输出 key；同 key 多路 matchName 信息不会透出。
