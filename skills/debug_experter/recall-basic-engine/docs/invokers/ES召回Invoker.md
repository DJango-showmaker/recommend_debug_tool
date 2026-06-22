# ES 召回 Invoker

## 一句话用途

解释 `CommonESRecallProcessor` 及其子类在 invoker 层如何拼 ES query、执行缓存、解析返回字段，并把结果交回 processor 转成 `BasicRecallItem`。

## 覆盖范围

| Invoker | 主要入口 processor | 定位 |
| --- | --- | --- |
| `AbstractESInvoker` | `CommonESRecallProcessor` 及子类 | ES 请求、过滤、排序、返回解析底座 |
| `LiveActivityESInvoker` | `CommonESRecallProcessor` 默认分支、`ESItemAttrProcessor` | 活动/直播默认 ES 查询与部分活动结构解析 |
| `CommonTriggerESInvoker` | `TopicCommonEsRecallProcessor` | 通用 trigger ES 召回 |
| `VideoBoostESInvoker` | `VideoBoostESRecallProcessor`、`VideoCommonEsRecallProcessor` | 视频 trigger boost / filter 召回 |
| `SkuCmtESInvoker` | `SkuCmtESRecallProcessor` | SKU 评论 ES 召回 |
| `LiveSkuFilterESInvoker` | `LiveRecallFilterProcessor` | 直播 SKU 过滤查询 |

`CachedESInvoker` 虽不在 processor 中直接出现，但上述具体 invoker 多数继承它；缓存行为一并写在本文。

## 配置传递链路

```text
option
  -> CommonESRecallProcessor.doInitProcessorConfig()
  -> ESRecallConfig
  -> CommonESRecallProcessor.buildInvokerParam()
  -> ESInvokeParam
  -> AbstractESInvoker / CachedESInvoker / 具体 ES invoker
  -> ESRecallItem
  -> CommonESRecallProcessor.transESItemToBasicRecallItem()
```

processor 负责把 `sourceIncludes`、`storeFields`、`fieldMapping`、过滤配置、trigger 和 `matchCount` 等写进 `ESInvokeParam`。invoker 只返回 `ESRecallItem`，最终内部 item 字段和曝光过滤仍由 processor 完成。

## 公共请求构造

### 查询字段

`AbstractESInvoker.buildQuery()` 只遍历 `searchFields` 中配置了 `fieldConfig` 的字段。

| `fieldConfig[field].type` | 行为 |
| --- | --- |
| `text` | 用 `searchQuery` / `searchQueryParam` 和 trigger 扩展词构造 `match` 或 `match_phrase` |
| `keyword` | 用同一批词构造 `termsQuery` |

`phraseSearch=true` 时，每个 query 单独加 `match_phrase`。否则 text 字段会把所有 query 拼成一个空格分隔字符串。

如果 `searchFields` 非空，但最终没有任何 query clause，会抛 `lack query, abort`，再由 `FlowProcessor` 兜底为空输出。

### trigger 扩展

`LiveActivityESInvoker`、`CommonTriggerESInvoker`、`SkuCmtESInvoker` 会先调用 `triggerToQueryExpansions()`，把输入 `TriggerItem.triggerKey` 追加到 `queryExpansions`。这些 trigger 不是默认作为 filter，而是参与 `buildQuery()` 的搜索词。

`VideoBoostESInvoker` 额外把 trigger 做成 filter：

- `isTriggerRequired=true` 且 trigger 为空时直接返回空。
- `triggerParamName` 非空时，对该 ES 字段加 `termsQuery`。
- `triggerParamName` 包含 `tag` 时，会先按 triggerKey 频次降序、首次出现位置升序取前 N；同一个 `jimKey` 只保留前 5 个 triggerKey 参与统计。
- 其他字段路径直接对非空 triggerKey 去重取前 N。

### 过滤

公共 filter 来源有四类：

| 来源 | 生效点 |
| --- | --- |
| `defaultFilter` | `buildDefaultFilters()`，List -> `termsQuery`，单值 -> `termQuery` |
| `requestFilter` | 从 `ProcessContext` 取值，字符串按逗号拆成 `termsQuery` |
| `notEmptyFilters` | 转成 `existsQuery` |
| `esRequestFilterItems` | 经 `ESFilterItem.buildCriteria()` 转成 `EsCriteria`，有 `group` 时组内 AND、组间 OR |

`rangeFilter` 支持普通 `gte`，以及特殊值 `last7d`、`last30d`。后两个用当前时间和 `DateUtils.NumberOfDaysStartUnixTime()` 拼范围。

`nestedRangeFilter` 支持：

- `filterType=common`：普通 terms。
- `filterType=range`：`cmpLeftKey <= value && cmpRightKey >= value`。
- `valueFrom=config`：直接用配置值。
- `valueFrom=context`：从 `ProcessContext` 取值。

`LiveSkuFilterESInvoker` 覆盖 `buildFilters()`，只执行 `ESInvokeParam.bizFilterFunc`，不走上面的通用 default/request/filterItems 逻辑。

### script / distinct / sort / timeout

- `esQueryScript` 非空时用 `scriptQuery` 放进 filter。
- `distinctKey` 非空时设置 ES collapse。
- 有 `functionScoreConfig` 时固定按 `_score desc` 排序。
- 没有 function score 时才使用 `sortConfig`；`sortType` 只支持 `asc` / `desc`。
- `timeout` 会写进 `SearchSourceBuilder.timeout(new TimeValue(timeout))`。如果为 0，也会传 0。

## 返回字段解析

`AbstractESInvoker.parseSearchDocument()` 会把 ES 返回字段写进 `ESRecallItem.extData`：

- `needSource=true` 时从 `requestSourceFields` 读取 `_source`。
- `requestSourceFields` 为空时回退 `sourceIncludes`。
- `storedFields` 非空时读取 `DocumentField`。
- `fieldMapping` 命中时改成本地字段名。
- `multiValues` 中的字段保留 List；不在其中的 List 会用逗号 join 成字符串。
- `matchScore` 取 ES hit score。

公共解析要求 `extData` 中最终能找到 `pkField`，否则抛 `lack pkField`。

`LiveActivityESInvoker` 和 `SkuCmtESInvoker` 覆盖请求执行和解析，直接把返回转成 `ESRecallItem` 列表：

- `LiveActivityESInvoker` 会按 `activityType` 走不同活动解析分支；默认分支要求 `pkField` 和 `skuFieldName` 有值。
- `SkuCmtESInvoker` 用 `pkField` 作为 itemKey，其他字段按 `fieldMapping` 或原字段名写入 ext。

## 缓存

`CachedESInvoker` 支持两种缓存：

| 配置 | 行为 |
| --- | --- |
| `commonCacheConfig.remote=true` | 用 `ESRepoCacheUtil` 读写远端 JimDB cache |
| `cache=true` | 用 `CacheManager` 本地 cache |

两种缓存 key 都来自最终 ES DSL 的 murmur3 hash。DSL 为空时直接跳过缓存。

注意：`CommonTriggerESInvoker` 的三个 cache key getter 当前互相返回错位字段，监控 key 口径可能不如命名直观；这不影响缓存结果本身。

## 和 processor 的边界

invoker 返回的是 `ESRecallItem`，不是最终 `BasicRecallItem`。下面这些行为仍在 processor：

- 按 `type` 把 `ESRecallItem` 转成内容、视频、SKU 等内部字段。
- 把 `matchName`、`matchPriority`、`rowConfig` 写入 `BasicRecallItem`。
- 执行 `ExposureUtils.filter()`。
- 执行 `transScoreExpr`。
- 根据 `triggerParamName` 从结果字段与输入 trigger 求交集，写 `keyList`。

因此排查 ES 召回时要先分清：ES 请求没命中，看 invoker；结果命中但输出字段、过滤、分数不对，看 processor 转换阶段。

## 注意事项

- `CommonESRecallProcessor` 默认创建的是 `LiveActivityESInvoker`，不是 `CommonTriggerESInvoker`。
- trigger 在多数 ES invoker 中只是 query expansion；只有 `VideoBoostESInvoker` 明确加 trigger filter。
- `sourceIncludes` 为空会让 `needSource=false`，返回字段依赖 stored fields 和具体解析分支。
- `LiveSkuFilterESInvoker` 会绕过通用 filter 构造，只执行业务 filter function。
- `sortConfig` 在配置了 `functionScoreConfig` 时不会参与最终排序。
