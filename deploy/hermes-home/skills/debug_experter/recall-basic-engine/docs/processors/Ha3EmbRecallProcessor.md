# Ha3EmbRecallProcessor

## 一句话用途

从 `ProcessContext` 读取 query 向量，把它填进 HA3 SQL 模板，调用 HA3 QRS `searchSql`，再把返回行转成内部 recall item。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / 向量召回 |
| 流程位置 | `process_ctx / 向量准备节点 -> Ha3EmbRecallProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、`UserEmbFetchProcessor` 或其他写入 query 向量的 context 节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` |
| 作用边界 | 消费已准备好的向量并生成 `BasicRecallItem`，不负责生成向量，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/rag/Ha3EmbRecallProcessor.java`
- 父类：`AbstractEmbRecallProcessor`
- Invoker：`Ha3EmbRecallInvoker`
- Config：`Ha3RecallConfig`
- 公共规则：[`../invokers/HA3向量召回Invoker.md`](../invokers/HA3向量召回Invoker.md)
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 它在整张图里的位置

典型链路：

```text
process_ctx / 向量准备节点 -> Ha3EmbRecallProcessor -> Merge -> Adapter
```

它不生成向量，只消费已经写入请求上下文的向量字段。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`，每条 `SimpleDoc` 内部带 `brBasicRecallItem`。
- 读 context：`queryVecParamName`、`topNParamName`、`reqFilters[].value`、动态数据源、过滤集合。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | 传给 invoker；请求地址实际由 provider 逻辑决定 |
| `assemblyQuery` | string | 无 | 请求构造 | HA3 SQL 模板 |
| `queryVecParamName` | string | 无 | 请求构造 | 从 context 取 query 向量 |
| `topN` | int/string | `0` | 请求构造 | 静态召回数量 |
| `topNParamName` | string | 无 | 请求构造 | 动态覆盖 topN |
| `reqFilters` | list | 无 | 请求构造 | 从 context 取值后拼动态过滤 |
| `defaultFilters` | list | 无 | 请求构造 | 设计上是静态过滤；当前实现疑似未正确使用 |
| `kvPairs` | map | 无 | 请求构造 | 追加 HA3 kvpair |
| `pk_field` | string | 无 | 返回解析 | 用指定列覆盖 `recallItemId` |
| `type` | int/string | `0` | item 构造 | 写入 item type |
| `timeout` | int/string | `0` | HTTP 请求 | HA3 请求超时 |
| `rowConfig` | map | 无 | item extData | 固定补字段 |
| `extraFields` | list | 无 | item extData | 公共参数保留，HA3 解析主要按 SQL 列 |
| `outputDefaultExtraFields` | string | `false` | item extData | 公共参数 |
| `filterByContent` | boolean | `true` | 过滤 | 内容过滤 |
| `filterBySku` | boolean | `true` | 过滤 | SKU 过滤 |
| `filterByAuthor` | boolean | `false` | 过滤 | 作者过滤 |
| `filterExtFields` | map | 无 | 过滤 | 额外维度过滤 |
| `cache` / `cacheConfig` | string/object | `false` | HTTP invoker | 缓存路径需谨慎实测 |
| `host` | string | 无 | 仅解析 | 当前未看到用于拼请求地址 |

## 真实执行逻辑

1. `AbstractEmbRecallProcessor` 声明输入/输出并解析 embedding 通用字段。
2. `Ha3EmbRecallProcessor` 额外读取 `assemblyQuery`、`kvPairs`、`host`。
3. `doInvokeProcess()` 读取第 0 个匿名依赖中的 `ProcessContext`。
4. 构造 `Ha3EmbRecallInvoker` 并设置 `type`、`timeout`、`bizId`。
5. invoker 从 context 读取向量和 topN。
6. 替换 SQL 模板中的 `{queryVec}`、`{topN}`。
7. 拼接过滤和 kvPairs。
8. POST 到 HA3 QRS `searchSql`。
9. 解析 `sql_result.column_name` 和 `data`。
10. 转成 `BasicRecallItem` 后输出。

请求和解析细节见 [`HA3向量召回Invoker`](../invokers/HA3向量召回Invoker.md)。

## SQL 返回字段建议

SQL 最好显式 alias 关键列：

- 主键：`recallItemId`，或配置 `pk_field`。
- 分数：`matchScore`。
- 作者：`authorId`，如果后续过滤或 adapter 需要。
- 其他要透传的字段：使用稳定字段名。

如果没有稳定 `recallItemId`，后续去重、merge、adapter 都容易出问题。

## 注意事项 / 已知疑点

- `queryVecParamName` 指向的值为空会抛异常，最终通常空输出。
- `topN` 最终必须大于 0。
- `host` 当前只是被读入 config，未看到直接参与请求 URL。
- `defaultFilters` 当前实现疑似读错字段。
- `cache=true` 需要实测确认 cache key 是否有效。

## 最小可用示例

```json
{
  "id": "ha3_emb_recall",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.rag.Ha3EmbRecallProcessor",
  "option": {
    "assemblyQuery": "select sku_id, sku_id as recallItemId, vector_score('embedding_index') as matchScore, title from content_table where MATCHINDEX('embedding_index', '{queryVec}&n={topN}')",
    "queryVecParamName": "queryVec",
    "topN": 100,
    "type": "2",
    "timeout": 50,
    "pk_field": "sku_id",
    "kvPairs": {
      "databaseName": "database",
      "formatType": "full_json"
    },
    "rowConfig": {
      "matchName": "ha3_emb_recall"
    }
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "ha3_emb_recall_item" }]
}
```
