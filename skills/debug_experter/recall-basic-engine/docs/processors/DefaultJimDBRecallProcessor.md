# DefaultJimDBRecallProcessor

## 一句话用途

JimDB 召回类 processor 的公共父类：负责解析 JimDB 数据源、key/value 模板、shard、缓存、过滤和输出字段等通用配置，并提供一条可直接按 `ProcessContext -> JimDB -> MaterialItems` 执行的基础召回路径。

多数业务图不会直接使用它，而是使用 `TriggerFetchProcessor`、`KVScanProcessor`、`KKVScanProcessor` 或它们的子类。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / JimDB 通用召回父类 |
| 流程位置 | `process_ctx -> DefaultJimDBRecallProcessor/子类 -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、曝光/负反馈等 context 准备节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` |
| 作用边界 | 从 JimDB 生成新的 `BasicRecallItem`；父类本身不消费 trigger，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/DefaultJimDBRecallProcessor.java`
- 父类：`FlowProcessor`
- 默认 Invoker：`CommonJimDBInvoker`
- 公共规则：[`../invokers/JimDB召回Invoker.md`](../invokers/JimDB召回Invoker.md)
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖声明为 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`。
- 读 context：动态数据源、动态 key/value pattern、key 占位符、版本信息、过滤集合。
- 写 context：不写。

图上额外依赖曝光或负反馈节点时，通常只是为了让这些节点先把过滤集合写入 `ProcessContext`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | JimDB 数据源，可从 context 动态覆盖 |
| `keyPattern` / `keyPatternParamName` | string | 无 | 请求构造 | JimDB key 模板 |
| `valuePattern` / `valuePatternParamName` | string | 无 | value 解析 | JimDB value 到 `SimpleDoc` 的解析模板 |
| `jimValueType` | string | 默认 string | JimDB 读取 | 区分 string/hash；通用 zset 路径未实现 |
| `type` | int/string | `0` | item 构造 | 写入 `BasicRecallItem.type` |
| `timeout` | int/string | `0` | JimDB 请求 | invoker 等待超时 |
| `batchSize` | int/string | `-1` | JimDB 请求 | 大于 0 时分批 |
| `shardNum` | int/string | `0` | key 扩展 | 扩展为多个 shard key |
| `randomShardNum` | int/string | `0` | key 扩展 | 随机抽部分 shard |
| `randomShardResultNum` | int/string | `0` | 随机 shard | 透传给 invoker |
| `filterByContent` | boolean | `true` | 过滤 | 内容维度过滤 |
| `filterBySku` | boolean | `true` | 过滤 | SKU 维度过滤 |
| `filterByAuthor` | boolean | `false` | 过滤 | 作者维度过滤 |
| `filterExtFields` | map | 无 | 过滤 | 额外维度过滤 |
| `recallExposureConfig` | object | 无 | 过滤 | 曝光过滤扩展配置 |
| `filterContextData` | string/bool | `true` | 过滤读取 | 是否读取 context 中的过滤集合 |
| `rowConfig` | map | 无 | item 构造 | 给输出 item 固定补字段 |
| `poolIdKey` | string | 无 | poolId 取值 | 指定 poolId 来源 |
| `extraFields` | list | 无 | extData | 指定透出字段 |
| `needDupExtData` | boolean | `false` | extData | 控制重复字段透出 |
| `outputDefaultExtraFields` | string | `false` | extData | 无 `extraFields` 时输出默认字段 |
| `IgnoreFormatMissingValue` | string | `false` | value 解析 | 字段缺失时是否尽量容忍 |
| `cache` / `cacheConfig` | string/object | `false` | invoker | 请求级缓存 |
| `versionInfoKey` | string | 无 | key source 注入 | 从版本 JimDB 中取当前目标 index 名 |
| `versionInfoDataSource` | string | `dataSource` | 版本读取 | 版本信息 JimDB 数据源 |
| `versionInfoCacheSeconds` | int/string | `60` | 版本读取 | 本地版本缓存 TTL |

## 真实执行逻辑

1. `dataSetUp()` 声明输入 `ProcessContext`，输出 `MaterialItems`。
2. `doInitProcessorConfig()` 解析 JimDB 公共配置到 `CommonRecallConfig`。
3. `afterInitProcessorConfig()` 初始化 key/value pattern 解析器。
4. `doProcess()` 读取第 0 个 `ProcessContext`。
5. `buildInvokerParam()` 写入 key 替换器、value 解析器、shard、cache、过滤和输出字段。
6. 如果配置 `versionInfoKey`，读取版本 JimDB，把 `targetIndexName` 注入到 invoker source 的 `__version_target_index_name__`。
7. 构造 `CommonJimDBInvoker` 并执行请求。
8. 把返回的 `SimpleDoc` 包成 `MaterialItems` emit。

## 版本信息注入

`versionInfoKey` 用于把线上版本表中的目标 index 名注入 key 模板。读取逻辑：

1. 从版本 JimDB `hGetAll(versionInfoKey)` 获取 `activeTargetIndexVersion`。
2. 用当前版本字段取 detail key。
3. `mGet(detailKey)` 后解析 JSON 中的 `targetIndexName`。
4. 写入 source key `__version_target_index_name__`，供 `{__version_target_index_name__}` 占位符替换。

版本值有本地缓存；过期时先返回旧值，并异步刷新。

## 注意事项 / 已知疑点

- 这是父类文档；业务图更常读具体子类文档。
- 直接使用本类时不会设置 `matchName`、`matchPriority`、`matchCount` 等 KV/KKV 子类字段。
- key 占位符缺失时通常会替换为空字符串，不一定报错。
- `jimValueType=zset` 在公共 `CommonJimDBInvoker` 中未实现。
