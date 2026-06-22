# AbstractEmbRecallProcessor

## 一句话用途

向量召回 processor 的抽象父类：解析 query 向量字段、topN、过滤、返回字段、缓存和召回公共字段，并把这些配置传给具体 HA3/Vearch/Tianji invoker。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / 向量召回父类 |
| 流程位置 | `process_ctx / 向量准备节点 -> AbstractEmbRecallProcessor子类 -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、`UserEmbFetchProcessor` 或其他写入 query 向量的节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` |
| 作用边界 | 父类只解析配置和构造公共 invoker 参数；实际请求由子类 invoker 完成 |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/rag/AbstractEmbRecallProcessor.java`
- 父类：`FlowProcessor`
- Config：`EmbRecallConfig`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`。
- 读 context：`queryVecParamName`、`topNParamName`、`reqFilters[].value`、过滤集合。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` | string | 无 | 子类 invoker | 向量服务或 HTTP/ES 数据源 |
| `topN` | int/string | `0` | 请求构造 | 静态召回数量 |
| `topNParamName` | string | 无 | 请求构造 | 从 context 动态覆盖 topN |
| `queryVecParamName` | string | 无 | 请求构造 | 从 context 读取 query 向量 |
| `requestParams` | map | 无 | 仅解析 | 当前父类只保存，子类是否使用看 invoker |
| `reqFilters` | list | null | 请求构造 | 动态过滤，value 被当作 context key |
| `defaultFilters` | list | null | 请求构造 | 静态过滤 |
| `sourceIncludes` | list | null | 返回字段 | 向量服务返回字段 |
| `embIndexName` | string | null | 请求构造 | 向量索引名 |
| `minScore` | double | `0.0` | 请求构造/过滤 | 最小相似度，具体语义看 invoker |
| `pk_field` | string | null | 返回解析 | 用指定字段覆盖 `recallItemId` |
| `type` | int/string | `0` | item 构造 | 写入 item type |
| `timeout` | int/string | `0` | 请求 | 子类请求超时 |
| `filterByContent` | boolean | `true` | 输出过滤 | 内容过滤配置 |
| `filterBySku` | boolean | `true` | 输出过滤 | SKU 过滤配置 |
| `filterByAuthor` | boolean | `false` | 输出过滤 | 作者过滤配置 |
| `filterExtFields` | map | 无 | 输出过滤 | 额外过滤维度 |
| `rowConfig` | map | 无 | item 构造 | 固定补字段 |
| `poolIdKey` | string | 无 | item 构造 | poolId 来源 |
| `extraFields` | list | 无 | extData | 输出额外字段 |
| `outputDefaultExtraFields` | string | `false` | extData | 默认字段透出 |
| `cache` / `cacheConfig` | string/object | `false` | invoker | 请求级缓存 |
| `filterContextData` | string/bool | `true` | 过滤读取 | 是否读取 context 过滤集合 |

## 真实执行逻辑

1. `dataSetUp()` 声明 `ProcessContext` 输入和 `MaterialItems` 输出。
2. `doInitProcessorConfig()` 把 option 解析进 `EmbRecallConfig` 子类。
3. `doProcess()` 调用子类实现的 `doInvokeProcess()`。
4. `buildInvokerParam()` 构造 `BasicRecallInvokeParam`，写入 cache、context、rowConfig、poolIdKey、extraFields、recallConfig 等。

## 注意事项

- 这是抽象父类；具体请求构造见 `Ha3EmbRecallProcessor`、`VearchEmbRecallProcessor`、`TianjiEmbRecallProcessor`。
- `EmbRecallConfig` 中有 `efSearch`、`metricType` 字段，但当前父类没有从 option 解析它们。
- 父类解析了曝光过滤字段，但是否实际过滤取决于具体 invoker/processor 路径。
