# HA3 向量召回 Invoker

## 一句话用途

解释 `Ha3EmbRecallProcessor` 和 `Ha3EmbRecallInvoker` 如何把请求上下文中的向量拼进 HA3 SQL，调用 QRS `searchSql`，再把返回行转成 `BasicRecallItem`。

Vearch / Tianji 分支见 [`Vearch与Tianji向量召回Invoker`](Vearch与Tianji向量召回Invoker.md)。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/rag/Ha3EmbRecallProcessor.java`
- 父类：`AbstractEmbRecallProcessor`
- Invoker：`src/main/java/com/jd/gie/content/recall/basic/operator/third/rag/Ha3EmbRecallInvoker.java`
- 配置：`EmbRecallConfig`、`Ha3RecallConfig`
- 解析工具：`QrsSearchSqlHelper`

## 请求构造

`Ha3EmbRecallInvoker.requestParse()` 主要做：

1. 从 `ProcessContext` 读取 `queryVecParamName` 指向的向量。
2. 计算 `topN`。
3. 替换 `assemblyQuery` 中的 `{queryVec}` 和 `{topN}`。
4. 拼接 `reqFilters`。
5. 拼接 `defaultFilters`。
6. 追加 `kvPairs`。
7. 返回 `{ "assemblyQuery": finalQuery }`。

### queryVec

`queryVecParamName` 指向的值为空时会抛异常，最终这一路通常由框架兜底为空输出。

### topN

如果配置 `topNParamName`，优先从 `ProcessContext` 读取动态值；读取不到或解析失败时回退静态 `topN`。

最终 `topN <= 0` 会抛异常。

### reqFilters

`reqFilters` 中每条规则的 `value` 被当作 `ProcessContext` 字段名读取。读到值后拼成：

```text
field + operation + reqValue
```

### defaultFilters

代码意图是拼静态过滤，但当前实现里 `buildDefaultFilterQuery()` 检查并遍历的是 `reqFilters`，不是 `defaultFilters`。因此只配置 `defaultFilters` 时可能不生效。

### kvPairs

`kvPairs` 会追加到 SQL 的 HA3 kvpair 部分，形如：

```text
&&kvpair=databaseName:xxx;formatType:full_json
```

## 请求地址

`host` 会被读入 `Ha3RecallConfig`，但当前 `Ha3EmbRecallInvoker` 没有使用它拼 URL。

实际请求由 `QrsSearchSqlHelper.postSearchSql()` 完成，provider 来自 `Ha3QrsSQLProviders` / 注册中心逻辑。

## 返回解析

当前解析期待 HA3 返回：

```json
{
  "sql_result": {
    "column_name": ["recallItemId", "matchScore", "title"],
    "data": [["123", 0.98, "example"]]
  }
}
```

解析逻辑按列名映射：

- 内置列写入 `BasicRecallItem` 属性，例如 `recallItemId`、`matchScore`、`authorId`。
- 其他列写入 `extData`。
- 配置了 `pk_field` 时，用该列值覆盖 `recallItemId`。
- `rowConfig` 会继续补进 `extData`。
- 最后设置 `recallItemKey = recallItemId`。

SQL 中最好显式 alias 关键列，避免后续 Merge/Adapter 缺字段。

## 注意事项

- `assemblyQuery` 必须和 `{queryVec}`、`{topN}` 占位符保持一致。
- `topN` 最终必须大于 0。
- `host` 当前仅被解析，未看到用于请求地址。
- `defaultFilters` 当前实现疑似读错字段。
- 公共 `SimpleHttpRecallInvoker` 的 map cache key 当前返回 null，`cache=true` 要谨慎实测。
