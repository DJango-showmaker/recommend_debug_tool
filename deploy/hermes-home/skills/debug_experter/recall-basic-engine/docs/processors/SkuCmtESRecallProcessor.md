# SkuCmtESRecallProcessor

## 一句话用途

从 ES 拉 SKU 评论类内容召回，并把 ES 主键作为 article 类型的 `recallItemId` 输出。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / SKU 评论 ES 召回 |
| 流程位置 | `process_ctx / Trigger -> SkuCmtESRecallProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、可选 trigger 节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`RecallResultAdapterProcessor` |
| 作用边界 | 调 ES 生成 article 类型 `BasicRecallItem`，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/SkuCmtESRecallProcessor.java`
- 父类：`CommonESRecallProcessor`
- Invoker：`SkuCmtESInvoker`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：继承父类，第 0 个匿名依赖是 `ProcessContext`，第 1 个可选匿名依赖是 trigger `MaterialItems`。
- 输出：第 0 个匿名 emit 是 `MaterialItems`。
- 读 context：ES request filter、动态 `matchCount`、`pool_id`、曝光过滤集合。
- 写 context：不写。

## 当前真正生效的 option 字段

复用 ES 公共字段，重点字段：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` | string | 无 | invoker 初始化 | ES 数据源 |
| `indexName` | string | 无 | ES 请求 | 查询 index |
| `pkField` | string | 无 | 返回解析 | ES 主键，写入 `recallItemId` |
| `type` | int/string | `0` | item 转换 | 当前只支持 `Type.article` |
| `sourceIncludes` / `fieldMapping` | list/map | 空 | 返回解析 | 回填 extData |
| `matchCount` / `matchCountParamName` | int/string | `-1` | ES size | size 默认回退 1000 |
| `matchName` / `matchPriority` | string/int | `""` / `0` | item 构造 | 召回路信息 |
| `rowConfig` | map | 空 | item 构造 | 固定补字段 |
| `triggerParamName` | string | 无 | keyList | 继承父类 trigger keyList 逻辑 |
| `filterByContent` / `filterBySku` | boolean | `true` | 输出过滤 | 曝光/负反馈过滤 |

## 真实执行逻辑

1. 读取 `ProcessContext` 和可选 trigger。
2. `createESInvoker()` 返回 `SkuCmtESInvoker`。
3. invoker 构造 ES 查询，查询结果由 `pkField` 取主键，`score` 取分数，其余字段填入 `ESRecallItem`。
4. processor 自己重写 `transESItemToBasicRecallItem()`：
   - 新建 `BasicRecallItem`。
   - `recallItemKey = esItem.itemKey()`。
   - 仅当 `type == Type.article` 时设置 `recallItemId = esItem.itemKey()`。
   - 其他 `type` 直接抛异常。
5. 把 ES extData / multiValueData 放入 item.extData。
6. 从 context 读取 `pool_id`，支持 string 或 list，写入 `item.poolId`。
7. 写入 score、type、matchPriority、rowConfig 和 trigger keyList。
8. 做曝光过滤、分数转写并 emit。

## 注意事项 / 已知疑点

- 当前只支持 `Type.article`；配置成 sku/video/contentId 会抛异常。
- `doProcess()` 中声明了本类自己的 `scoreCompiledExpr` 字段，但初始化逻辑在父类字段上，当前子类字段可能一直为 null，导致 `transScoreExpr` 不生效。
- `pool_id` 如果是空 list，代码直接取第 0 个可能异常。
