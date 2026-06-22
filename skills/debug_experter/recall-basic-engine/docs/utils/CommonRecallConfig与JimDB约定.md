# CommonRecallConfig 与 JimDB 约定

这份文档是 JimDB 类 processor 的配置字段速查。更细的请求构造、value 解析、过滤、去重、排序和截断规则见 [`../invokers/JimDB召回Invoker.md`](../invokers/JimDB召回Invoker.md)。

## 1. 覆盖范围

主要覆盖：

- `TriggerFetchProcessor`
- `KVScanProcessor`
- `KKVScanProcessor`
- `CommonExposureJimDBFetchProcessor`
- 继承 `DefaultJimDBRecallProcessor` / `DefaultGeneralTriggerProcessor` 的部分节点

共同链路：

```text
option
  -> CommonRecallConfig
  -> BasicRecallInvokeParam
  -> CommonJimDBInvoker / 子类 invoker
```

## 2. 字段状态分类

| 状态 | 含义 |
| --- | --- |
| 公共生效 | 多个 JimDB 节点都会读并传给 invoker |
| 条件生效 | 只有特定 processor 或字段组合下生效 |
| 仅解析/疑点 | 代码中有字段，但当前主路径未看到稳定消费 |

单篇 processor 文档会列出该节点真正使用的字段。

## 3. 数据源和请求 key

| 字段 | 默认值 | 生效点 | 说明 |
| --- | --- | --- | --- |
| `dataSource` | 无 | invoker 初始化 | JimDB 数据源 key |
| `dataSourceParamName` | 无 | `CommonRecallConfig.getDataSource()` | 从 `ProcessContext` 动态覆盖数据源 |
| `keyPattern` | 无 | `CommonJimDBInvoker.requestParse()` | JimDB key 模板 |
| `keyPatternParamName` | 无 | `DefaultJimDBRecallProcessor.getKeyPattern()` | 从 `ProcessContext` 动态覆盖 key 模板 |
| `shardNum` | `0` | key 扩展 | 自动查询 `key_0...key_n` |
| `randomShardNum` | `0` | key 扩展 | 随机抽部分 shard |
| `randomShardResultNum` | `0` | invoker param | 当前主文档不展开，使用前需追消费点 |
| `poolIdKey` | 无，常用 `pool_id` | key/source/poolId 补齐 | 指定 poolId 字段名 |
| `versionInfoKey` | 无 | key source 注入 | 从版本信息 key 读取 target index/prefix |
| `versionInfoDataSource` | 回退 `dataSource` | 版本信息读取 | 版本信息所在 JimDB 数据源 |
| `versionInfoCacheSeconds` | `60` | 版本信息缓存 | target index/prefix 缓存时间 |

占位符缺失时，当前通常替换为空字符串而不是报错。

## 4. value 解析

| 字段 | 默认值 | 生效点 | 说明 |
| --- | --- | --- | --- |
| `valuePattern` | 无 | value parser | 描述 JimDB value 字段结构 |
| `valuePatternParamName` | 无 | valuePattern 获取 | 从 `ProcessContext` 动态覆盖 value 模板 |
| `type` | `0` | parser / item 构造 | JimDB value 类型枚举 |
| `jimValueType` | string 路径 | `CommonJimDBInvoker.getMatchDocs()` | `string` / `hash` 等 |
| `IgnoreFormatMissingValue` | `false` | parser | 字段缺失时是否容忍 |

典型 valuePattern：

```text
brTriggerId:;
brItemId:brValueScore,brAuthorId,cid3,sku,tag;
brItemId|brExpoTimeStamp,
```

`jimValueType=zset` 在公共 `CommonJimDBInvoker` 中未实现，不要当作通用能力。

## 5. 请求控制

| 字段 | 默认值 | 生效点 | 说明 |
| --- | --- | --- | --- |
| `timeout` | `0` | invoker 请求 | 请求等待时间，部分节点也可能用于框架异步超时 |
| `batchSize` | `-1` | invoker 请求 | 大于 0 时分批 |
| `cache` | `false` | invoker 请求 | 开启请求级缓存 |
| `cacheConfig` | 默认 cacheName=节点名 | cache 初始化 | cache 细节配置 |

`cache` 的 key 和粒度由具体 invoker 决定，使用前应看 invoker 文档。

## 6. Trigger 字段

主要由 `DefaultGeneralTriggerProcessor` 和 `TriggerFetchInvoker` 使用。

| 字段 | 默认值 | 说明 |
| --- | --- | --- |
| `triggerCount` | `-1` | trigger 总截断数 |
| `triggerCountParamName` | 无 | 从请求动态覆盖 triggerCount |
| `triggerSortStrategy` | `index` | `rank` 时按 triggerScore 排序 |
| `sortDirection` | 无 | trigger rank 排序方向 |
| `triggerType` | `0` | 写入 `TriggerItem.triggerType` |
| `multiTriggerCount` | 无 | `UserInterestMerge` 可按 triggerName 控制每路数量 |

`CommonUADSTriggerProcessor` 虽不走 `TriggerFetchInvoker`，但会在自身输出阶段消费 `triggerCount` 做 UADS trigger 截断；`triggerSortStrategy` 仍只属于 JimDB trigger 路径。

## 7. Recall 字段

主要由 `KVScanProcessor`、`KKVScanProcessor` 和对应 invoker 使用。

| 字段 | 默认值 | 说明 |
| --- | --- | --- |
| `matchName` | `""` | 召回路名称，供 Merge/Adapter 使用 |
| `matchPriority` | `0` | Merge 分组优先级 |
| `matchCount` | `-1` | 整路总截断数 |
| `matchCountParamName` | 无 | 从请求动态覆盖 matchCount |
| `recallSortStrategy` | 无 | `rank` / `random` 等 |
| `sortDirection` | 无 | 排序方向，具体支持值依 invoker |
| `transScoreExpr` | 无 | KKV 输出前用 MVEL 重写 `matchScore` |

`matchCount` 是整路总上限，不是每 shard 或每 trigger key 上限。

## 8. KKV 每 key 字段

只在 `KKVScanProcessor` 主路径中生效。

| 字段 | 默认值 | 说明 |
| --- | --- | --- |
| `triggerCountPerKey` | `-1` | 每个 JimDB key 的局部截断数 |
| `triggerCountPerKeyParamName` | 无 | 动态覆盖每 key 截断数 |
| `triggerCountPerKeySortStrategy` | 无 | 每 key 内 `random` / `rank` |
| `triggerPerKeyDetailConfig` | 无 | 分段取数，优先于普通每 key 策略 |

当前每 key `rank` 路径表现偏低分优先，见 [`代码行为疑点清单`](代码行为疑点清单.md)。

## 9. 过滤字段

| 字段 | 默认值 | 说明 |
| --- | --- | --- |
| `filterByContent` | `true` | 内容维度过滤 |
| `filterBySku` | `true` | SKU 维度过滤 |
| `filterByAuthor` | `false` | 作者维度过滤 |
| `filterContextData` | `true` | 是否读取 context 过滤集合 |
| `filterExtFields` | 无 | 额外维度到 extData 字段映射 |
| `recallExposureConfig` | 无 | 满足条件时跳过过滤 |

默认过滤不是全关。只要 context 中已有 content/sku 过滤集合，recall 路径就可能默认过滤。

过滤数据结构见 [`过滤模型说明`](过滤模型说明.md)。

## 10. 输出 extData 字段

| 字段 | 默认值 | 说明 |
| --- | --- | --- |
| `extraFields` | 无 | 指定从 doc/source/rowSource 带出的字段 |
| `outputDefaultExtraFields` | `false` | 未配 `extraFields` 时输出默认可见字段 |
| `rowConfig` | 无 | 每条 item 固定补充字段 |
| `needDupExtData` | `false` | 部分路径使用，当前 JimDB 主文档不展开 |

`rowConfig` 适合写 `deliverMode` 这类整路固定标签。

## 11. 动态参数规则

带 `xxxParamName` 的字段通常表示：

1. 先从 `ProcessContext` 读取动态值。
2. 取不到或解析失败时回退静态字段。
3. 最终写入 invoke param。

常见动态字段：

- `dataSourceParamName`
- `keyPatternParamName`
- `valuePatternParamName`
- `triggerCountParamName`
- `triggerCountPerKeyParamName`
- `matchCountParamName`

具体回退行为以对应 processor/util 为准。

## 12. 排查建议

结果为空时优先检查：

1. `dataSource` 是否能解析到 JimDB 配置。
2. `keyPattern` 占位符是否被替换成预期值。
3. `valuePattern` 是否和 JimDB value 格式一致。
4. 默认过滤是否把结果过滤掉。
5. `matchCount` / `triggerCount` / `triggerCountPerKey` 是否作用域理解错误。
6. 是否命中了 [`代码行为疑点清单`](代码行为疑点清单.md) 中的实现疑点。
