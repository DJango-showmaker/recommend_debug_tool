# TopicCommonEsRecallProcessor

## 一句话用途

使用 `CommonTriggerESInvoker` 做 topic / trigger 型 ES 召回的轻量子类，主要差异是换 invoker 和设置 topic 相关缓存 UMP key。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / Topic ES 召回 |
| 流程位置 | `process_ctx / Trigger -> TopicCommonEsRecallProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、`TriggerFetchProcessor`、`ConcatMultiTriggersProcessor` |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` |
| 作用边界 | 调 ES 生成新的 `BasicRecallItem`，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/TopicCommonEsRecallProcessor.java`
- 父类：`CommonESRecallProcessor`
- Invoker：`CommonTriggerESInvoker`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：继承父类，第 0 个匿名依赖是 `ProcessContext`，第 1 个可选匿名依赖是 trigger `MaterialItems`。
- 输出：第 0 个匿名 emit 是 `MaterialItems`。
- 读 context：trigger 解析、动态 `matchCount`、request filter、曝光过滤集合。
- 写 context：不写。

## 当前真正生效的 option 字段

本类没有新增业务字段，复用 `CommonESRecallProcessor`：

| 字段 | 说明 |
| --- | --- |
| `dataSource`、`indexName`、`pkField` | ES 数据源和 index |
| `triggerParam`、`triggerParamName`、`isTriggerRequired` | trigger 型查询 |
| `matchCount` / `matchCountParamName` | ES size |
| `sourceIncludes`、`storeFields`、`fieldMapping`、`multiValues` | 返回字段 |
| `defaultFilter`、`requestFilter`、`esRequestFilterItems`、`rangeFilter` | ES 过滤 |
| `sortConfig`、`funcScoreConfig`、`distinctKey` | 排序、打分、去重 |
| `filterByContent`、`filterBySku`、`filterByAuthor` | 输出过滤 |

## 真实执行逻辑

1. 父类解析 ES 公共配置。
2. `createESInvoker()` 返回 `CommonTriggerESInvoker`。
3. invoker 先执行 `triggerToQueryExpansions()`，把 trigger 转成 ES 查询条件。
4. 构造 bool query、function score、过滤、range、script、collapse、fetch 和 sort。
5. ES size 默认：`returnCount <= 0` 时使用 10。
6. 父类把返回结果转成 `BasicRecallItem`，过滤后 emit。

## 注意事项 / 已知疑点

- 本类只改 invoker，不改 item 转换逻辑；`type` 仍按父类规则解释。
- `TopicCommonEsRecallProcessor` 设置缓存 UMP key 的代码疑似写错：最后一次调用仍是 `setCacheHitUmpKey(cacheSizeUmpKey)`，会覆盖 cache hit key，而不是设置 cache size key。
- `CommonTriggerESInvoker` 的 cache size / request hit getter 命名和值也有互换迹象，使用缓存监控时建议实测。
