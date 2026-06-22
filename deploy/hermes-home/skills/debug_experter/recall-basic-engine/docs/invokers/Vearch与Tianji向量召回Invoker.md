# Vearch 与 Tianji 向量召回 Invoker

## 一句话用途

解释 `VearchEmbRecallProcessor` 和 `TianjiEmbRecallProcessor` 的 invoker 如何读取向量、构造向量检索请求，并把结果转成 `BasicRecallItem`。

HA3 分支见 [`HA3向量召回Invoker`](HA3向量召回Invoker.md)。

## 覆盖范围

| Invoker | 入口 processor | 请求形态 |
| --- | --- | --- |
| `VearchEmbRecallInvoker` | `VearchEmbRecallProcessor` | `VearchClient.vectorSearch()` |
| `TianjiEmbRecallInvoker` | `TianjiEmbRecallProcessor` | QRS `searchSql` HTTP 请求 |

二者都继承 `SimpleHttpRecallInvoker`。该父类的 `cache=true` 路径当前用 `generateMapCacheKey(params)` 生成 cache key，但该方法返回 null；因此 HTTP 类向量召回的本地 cache 不宜只看配置判断可用性。

## 公共配置入口

`AbstractEmbRecallProcessor` 解析通用字段：

- `dataSource`
- `topN` / `topNParamName`
- `queryVecParamName`
- `requestParams`
- `reqFilters`
- `defaultFilters`
- `sourceIncludes`
- `embIndexName`
- `minScore`
- `pk_field`
- `timeout`
- `rowConfig`
- `filterByContent` / `filterByAuthor` / `filterBySku` / `filterExtFields`
- `cache` / `cacheConfig`
- `filterContextData`

当前 Vearch / Tianji invoker 自身不会调用 `ExposureUtils.filter()`；通用过滤字段主要是配置层保持一致，是否真正过滤要看 processor 或后续节点。

## VearchEmbRecallInvoker

### 请求构造

Vearch 分支额外读取：

- `dbName`
- `spaceName`

`requestParse()` 会：

1. 从 `ProcessContext` 读取 `queryVecParamName`。
2. 按逗号拆成 double 数组，格式错误会抛异常。
3. 解析 `topN`，动态 `topNParamName` 优先，缺失或解析失败回退静态 `topN`。
4. `topN <= 0` 时抛异常。
5. 构造 `SearchReq`：db、space、`embIndexName`、topK、HNSW 参数、source fields、minScore。
6. 把 `reqFilters` 和 `defaultFilters` 转成 `VearchFilter.FilterConfig`。
7. 从 `VearchClient` 的数据源配置补 `VearchMetaInfo`。

### filter 行为

- `reqFilters.value` 被当作 `ProcessContext` 字段名读取。
- `defaultFilters.value` 直接作为配置值。
- `operation.symbol` 传给 Vearch filter。
- 读不到请求值的 `reqFilters` 会跳过。

`VearchRecallConfig` 当前只声明了 `dbName`、`spaceName`，代码中出现的 `metricType` / `efSearch` 来自更高层配置模型；使用前要确认运行时 config 类是否实际带这些字段。

### 返回解析

`vectorSearch()` 返回的每个 `Doc` 会转成 `BasicRecallItem`：

- `recallItemId = docId`
- `matchScore = score`
- `type = recallConfig.type`
- `docData` 中的字段逐个写入 item
- `rowConfig` 继续补字段
- 若配置了 `pk_field`，用该字段值覆盖 `recallItemId`
- `recallItemKey = recallItemId`

请求或解析异常时返回 `MatchDocs.EMPTY_DOCS`。

## TianjiEmbRecallInvoker

### 请求构造

Tianji 分支额外读取：

- `assemblyQuery`
- `kvPairs`
- `sqlTimeout`
- `embeddingDim`
- `parallelism`

`buildAssemblyQueries()` 会：

1. 校验 `assemblyQuery`、`queryVecParamName`、queryVec、topN。
2. 把 queryVec 转成维度列表，支持字符串、数组、Collection。
3. 如果 `embeddingDim > 0` 且向量长度大于 embeddingDim，则按 embeddingDim 分段；不能整除时直接空返回。
4. 每段替换 `{queryVec}` 和 `{topN}`。
5. 拼接 req/default filters。
6. 通过 `QrsSearchSqlHelper.appendKvPairs()` 追加 kvPairs 和 timeout。

### topN 和 timeout

`topNParamName` 指向的动态值优先；缺失或解析失败时回退静态 `topN`。最终 `topN <= 0` 会空返回。

SQL timeout 规则：

- SQL 已带 `&&kvpair=` 且包含 `timeout:` 时，不再补。
- `sqlTimeout > 0` 时优先补 `timeout=sqlTimeout`。
- `kvPairs` 已包含 `timeout` 时不再补。
- 否则用 processor 的 `timeout`。

HTTP 调用仍会使用 invoker timeout；缺省窗口是 1000ms。

### filter 行为

`reqFilters` 和 `defaultFilters` 都会拼成 SQL 表达式：

- `reqFilters.value` 当作 `ProcessContext` 字段名读取。
- `defaultFilters.value` 直接作为配置值。
- 字母型 operation 会拼成 `field op value`，例如 `field in (...)`。
- 符号型 operation 会拼成 `field>=value`。
- 字符串值自动加单引号，数字、布尔、已加引号或括号的值保持原样。

### 并发和合并

如果 queryVec 被分成多段：

- 每个窗口最多并发 `parallelism` 个请求，未配置时最多 4 个。
- 每个窗口等待 `timeout`，未配置时 1000ms。
- 超时 future 会 cancel。
- 多段结果按 `recallItemId` 去重，保留分数更高的 doc。
- 最终按分数倒排并截断到 topN。

### 返回解析

Tianji 复用 `QrsSearchSqlHelper.parseSqlResultResponse()`。期望响应中有：

```json
{
  "sql_result": {
    "column_name": ["recallItemId", "matchScore"],
    "data": [["123", "0.95"]]
  }
}
```

解析会把列名写入 `BasicRecallItem`，`matchScore` 字符串会尝试转 double。配置 `pk_field` 时，会用该字段覆盖 `recallItemId`。

## 注意事项

- Vearch queryVec 必须是逗号分隔的数字字符串；Tianji 支持更多输入类型。
- Vearch 的请求失败会返回空；Tianji 的配置缺失也多为空返回，不一定抛到框架层。
- Tianji 多段向量会做跨段去重和分数倒排；Vearch 单次请求不做额外去重。
- 二者都没有在 invoker 层执行通用曝光过滤。
