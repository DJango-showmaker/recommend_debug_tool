# CommonESRecallProcessor

## 一句话用途

ES 召回类 processor 的公共父类：解析 ES 请求、触发词、过滤、排序、返回字段和曝光过滤配置，调用 ES invoker 后把命中的 `ESRecallItem` 转成内部 `BasicRecallItem`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / ES 召回父类 |
| 流程位置 | `process_ctx / trigger -> CommonESRecallProcessor/子类 -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`，可选 `TriggerFetchProcessor` / `ConcatMultiTriggersProcessor` |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor`、属性富化节点 |
| 作用边界 | 调 ES 生成新的 `BasicRecallItem`；不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/CommonESRecallProcessor.java`
- 默认 Invoker：`LiveActivityESInvoker`
- 配置：`ESRecallConfig`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 可选输入：如果匿名依赖数大于 1，第 1 个匿名依赖声明为 `MaterialItems<brTriggerItem>`。
- 输出：第 0 个匿名 emit 是 `MaterialItems<brBasicRecallItem>`。
- 读 context：动态 `matchCount`、`triggerParam`、请求过滤项、曝光过滤集合、pool_id 等。
- 写 context：不写。

如果没有第 1 个 trigger 输入，`getTriggerItems()` 会尝试按 `triggerParam` 从 context 解析 trigger。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` | string | 无 | invoker 初始化 | ES 数据源 |
| `indexName` | string | 无 | ES 请求 | 查询 index |
| `pkField` | string | 无 | 返回解析 | ES 主键字段 |
| `type` | int/string | `0` | item 构造 | 决定 `sku`、`contentId`、`video` 等转换逻辑 |
| `timeout` | int/string | `0` | ES 请求/等待 | 大于 0 时异步等待 |
| `matchCount` / `matchCountParamName` | int/string | `-1` | ES size | 返回条数，动态覆盖后写入 `returnCount` |
| `matchName` / `matchPriority` | string/int | `""` / `0` | item 构造 | 写入召回路信息 |
| `sourceIncludes` | list | 空 | ES fetch source | 返回 source 字段 |
| `storeFields` | list | 空 | ES stored fields | 返回 stored fields |
| `fieldMapping` | map | 空 | 返回解析 | ES 字段名到本地字段名映射 |
| `multiValues` | list | 空 | 返回解析 | 多值字段 |
| `searchFields` | list | 空 | query 构造 | 搜索字段 |
| `searchQueryParam` | string | 无 | query 构造 | 从请求取查询词 |
| `fieldConfig` | map | 空 | query 构造 | 字段级搜索配置 |
| `defaultFilter` | map | 空 | ES filter | 静态过滤 |
| `requestFilter` | map | 空 | ES filter | 旧式请求过滤配置 |
| `esRequestFilterItems` | list | 空 | ES filter | 从 context 转换成结构化过滤项 |
| `rangeFilter` / `nestedRangeFilter` | map | 空 | ES filter | range / nested range |
| `funcScoreConfig` | object | 无 | ES query | function score |
| `sortConfig` | list | 空 | ES sort | 排序配置 |
| `distinctKey` | string | 无 | ES collapse | 去重字段 |
| `esQueryScript` | string | 无 | ES query | 脚本查询 |
| `triggerParam` | string | 无 | trigger 解析 | 无 trigger 输入时从 context 取 trigger |
| `triggerParamName` | string | 无 | ES filter / keyList | trigger 对应 ES 字段 |
| `isTriggerRequired` | boolean | null | invoker | trigger 为空时是否直接空返回 |
| `triggerCount` / `triggerCountParamName` | int/string | `-1` | trigger 过滤 | trigger 上限 |
| `triggerSortStrategy` | string | `index` | trigger 处理 | trigger 排序策略 |
| `filterByContent` | boolean | `true` | 输出过滤 | 内容曝光过滤 |
| `filterBySku` | boolean | `true` | 输出过滤 | SKU 过滤 |
| `filterByAuthor` | boolean | `false` | 输出过滤 | 作者过滤 |
| `filterExtFields` | map | 无 | 输出过滤 | 额外维度过滤 |
| `filterContextData` | string/bool | `true` | 输出过滤 | 是否读 context 过滤集合 |
| `rowConfig` | map | 空 | item 构造 | 固定补字段 |
| `transScoreExpr` | string | 无 | 输出前 | MVEL 重写 `matchScore` |
| `cache` / `cacheConfig` | boolean/string | `false` | invoker | ES 请求缓存 |
| `commonCacheConfig` | object | 无 | invoker | ES 公共缓存配置 |

## 真实执行逻辑

1. `dataSetUp()` 声明 `ProcessContext`、可选 trigger 输入和 `MaterialItems` 输出。
2. `doInitProcessorConfig()` 解析 ES 通用字段，List/Map 配置会转成不可变集合。
3. `afterInitProcessorConfig()` 编译 `transScoreExpr`。
4. `doProcess()` 读取 `ProcessContext` 和 trigger 列表。
5. `createESInvoker()` 默认创建 `LiveActivityESInvoker`，子类可覆盖。
6. `buildInvokerParam()` 构造 `ESInvokeParam`，包含 index、returnCount、fetch 字段、过滤项、脚本、fieldMapping 等。
7. invoker 构造 ES query 并查询。
8. processor 把 `ESRecallItem` 转成 `BasicRecallItem`。
9. 调用 `ExposureUtils.filter()` 做曝光/负反馈过滤。
10. 如有 `transScoreExpr`，最后重写分数。
11. emit `MaterialItems`。

## BasicRecallItem 转换

`transESItemToBasicRecallItem()` 主要按 `type` 分支：

| `type` | 关键字段 |
| --- | --- |
| `sku` | `recallItemId = extData["skuId"]` |
| `contentId` | `recallItemId = liveId`，`subItemId = skuId`，`authorId = liveAuthorId`，`status = liveStatus` |
| `vid` / `verticalVideo` / `video` | `recallItemId = videoId/vid`，`subItemId = skuId`，`authorId = videoAuthorId` |

其他 ES 字段会放入 `extData`，`rowConfig` 会继续补字段。

## trigger keyList

如果配置 `triggerParamName` 且有 trigger 输入，processor 会：

1. 用 `fieldMapping` 找到结果字段名。
2. 从 item 的 `extData` 中取该字段。
3. 和输入 triggerKeys 求交集。
4. 交集写入 `BasicRecallItem.keyList()`。

如果该字段不在 `sourceIncludes` 中，代码会从 `extData` 中移除它，避免只是为了 debug 补充的 trigger 字段被透出。

## 注意事项 / 已知疑点

- 直接使用本类时默认 invoker 是 `LiveActivityESInvoker`，并不是通用 `CommonTriggerESInvoker`。
- `timeout > 0` 时依赖 context 中的 `bizProcessorExecutor`；缺失时可能走异常兜底。
- `sourceIncludes` 为空时 `needSource=false`，字段回填能力取决于 stored fields 和 invoker 解析。
- `filterByContent`、`filterBySku` 默认开启，ES 召回也会被上下文过滤集合影响。
