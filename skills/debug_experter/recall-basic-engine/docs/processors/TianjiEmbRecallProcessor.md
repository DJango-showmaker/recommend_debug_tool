# TianjiEmbRecallProcessor

## 一句话用途

从 `ProcessContext` 读取用户向量，把它拼进天机/HA3 风格 SQL 模板；如果一个请求包含多段向量，会并发执行多条 SQL，合并去重后输出 topN。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / Tianji 向量召回 |
| 流程位置 | `process_ctx / 向量准备节点 -> TianjiEmbRecallProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、`UserEmbFetchProcessor` |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` |
| 作用边界 | 消费已准备好的向量并生成 `BasicRecallItem`，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/rag/TianjiEmbRecallProcessor.java`
- 父类：`AbstractEmbRecallProcessor`
- Invoker：`TianjiEmbRecallInvoker`
- Config：`TianjiRecallConfig`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`。
- 读 context：`queryVecParamName`、`topNParamName`、`reqFilters[].value`。
- 写 context：不写。

## 当前真正生效的 option 字段

除 embedding 公共字段外，本类新增：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `assemblyQuery` | string | null | SQL 构造 | 必须包含 `{queryVec}`、`{topN}` 占位符 |
| `kvPairs` | map<string,string> | null | SQL 构造 | 追加 HA3 kvpair |
| `sqlTimeout` | int/string | `0` | SQL 构造 | 写入 kvpair timeout |
| `embeddingDim` | int/string | `0` | 向量切分 | 大于 0 时按维度切成多段 query |
| `parallelism` | int/string | `0` | 多段查询 | 并发窗口，默认最多 4 |
| `queryVecParamName` | string | null | SQL 构造 | 从 context 取向量 |
| `topN` / `topNParamName` | int/string | `0` | SQL 构造 | 每条 SQL topN，最终合并也按 topN 截断 |
| `reqFilters` | list | null | SQL 构造 | 从 context 取动态过滤值 |
| `defaultFilters` | list | null | SQL 构造 | 静态过滤 |
| `pk_field` | string | null | 返回解析 | 由 `QrsSearchSqlHelper` 解析时使用 |
| `timeout` | int/string | `0` | HTTP 请求 | 请求/整体等待超时 |

## 真实执行逻辑

1. processor 解析 `assemblyQuery`、`kvPairs`、`sqlTimeout`、`embeddingDim`、`parallelism`。
2. `doInvokeProcess()` 读取第 0 个 `ProcessContext`。
3. 构造 `TianjiEmbRecallInvoker` 并设置 `type`、`timeout`、`bizId`。
4. invoker 校验 `assemblyQuery` 和 `queryVecParamName`。
5. 从 context 读取 query 向量，支持 collection、数组或逗号分隔字符串。
6. 计算 topN，动态 topN 解析失败时回退静态 topN。
7. 如果 `embeddingDim > 0` 且向量长度大于它，则按 `embeddingDim` 切成多段；长度不能整除时返回空。
8. 每段向量替换 `{queryVec}` 和 `{topN}`。
9. 拼接动态/静态过滤条件和 kvPairs。
10. 单段向量直接执行一条 SQL；多段按 `parallelism` 并发窗口执行。
11. 多段结果按 `recallItemId` 去重，同 id 保留分数更高的 doc。
12. 按分数降序排序并截断 topN。
13. emit `MaterialItems`。

## 注意事项 / 已知疑点

- `assemblyQuery` 为空、query 向量为空或 topN <= 0 时返回空结果，不抛到外层。
- `sqlTimeout` 优先写入 kvpair；如果 SQL 已有 `timeout:` 或 `kvPairs` 已含 timeout，就不重复追加。
- 多段并发窗口的等待时间使用 processor `timeout`，未配置时默认 1000ms。
- 当前路径未看到显式 `ExposureUtils.filter()`。
