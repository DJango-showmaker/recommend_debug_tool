# VearchEmbRecallProcessor

## 一句话用途

从 `ProcessContext` 读取 query 向量，调用 Vearch 向量检索，并把返回 doc 转成内部 `BasicRecallItem`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / Vearch 向量召回 |
| 流程位置 | `process_ctx / 向量准备节点 -> VearchEmbRecallProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、`UserEmbFetchProcessor` |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` |
| 作用边界 | 消费已准备好的向量并生成 `BasicRecallItem`，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/rag/VearchEmbRecallProcessor.java`
- 父类：`AbstractEmbRecallProcessor`
- Invoker：`VearchEmbRecallInvoker`
- Config：`VearchRecallConfig`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`。
- 读 context：`queryVecParamName`、`topNParamName`、`reqFilters[].value`、过滤集合。
- 写 context：不写。

## 当前真正生效的 option 字段

除 `AbstractEmbRecallProcessor` 通用字段外，本类新增：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dbName` | string | 无 | Vearch 请求 | Vearch database |
| `spaceName` | string | 无 | Vearch 请求 | Vearch space |
| `embIndexName` | string | null | Vearch 请求 | search field |
| `queryVecParamName` | string | null | Vearch 请求 | 从 context 读取逗号分隔向量 |
| `topN` / `topNParamName` | int/string | `0` | Vearch 请求 | topK，必须大于 0 |
| `reqFilters` | list | null | Vearch filter | 从 context 动态读取过滤值 |
| `defaultFilters` | list | null | Vearch filter | 静态过滤值 |
| `sourceIncludes` | list | null | Vearch 请求 | 返回字段 |
| `minScore` | double | `0.0` | Vearch 请求 | 最小分数 |
| `pk_field` | string | null | 返回解析 | 用 docData 中该字段覆盖 `recallItemId` |

## 真实执行逻辑

1. processor 解析 `dbName`、`spaceName` 和 embedding 公共字段。
2. `doInvokeProcess()` 读取第 0 个 `ProcessContext`。
3. 构造 `VearchEmbRecallInvoker` 并设置 `type`、`timeout`、`bizId`。
4. invoker 从全局配置读取 `dataSource` 对应的 Vearch 数据源。
5. 从 context 读取 `queryVecParamName`，要求是逗号分隔的 double 字符串。
6. 解析 topN，动态 topN 读取失败时回退静态 topN。
7. 构造 `SearchReq`：db、space、searchField、searchVec、topk、HNSW 参数、fields、filters、minScore。
8. 调用 `VearchClient.vectorSearch()`。
9. 每个 doc 转成 `BasicRecallItem`：
   - `recallItemId` 默认是 `docId`。
   - `matchScore` 来自 Vearch score。
   - docData 字段写入 item。
   - `rowConfig` 继续补字段。
   - 若配置 `pk_field` 且字段存在，用该字段覆盖 `recallItemId`。
   - `recallItemKey = recallItemId`。
10. emit `MaterialItems`。

## 注意事项 / 已知疑点

- `queryVecParamName` 为空或向量格式错误会抛异常，最终通常空输出。
- `topN <= 0` 会抛异常。
- `EmbRecallConfig.metricType` 和 `efSearch` 会被 invoker 使用，但当前 processor 未从 option 解析，通常保持 null / 0。
- 当前路径未看到显式 `ExposureUtils.filter()`。
