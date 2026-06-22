# ESItemAttrProcessor

## 一句话用途

按输入 item 的 id 批量查询 ES 文档，把配置的 ES 字段补充到 `BasicRecallItem` 或 `extData` 中。

它是属性补全节点，不是召回节点：不生成新 item，不做 SKU 展开。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 召回后富化 / 属性补齐 |
| 流程位置 | `Recall / Merge 中间结果 -> ESItemAttrProcessor -> 后续 Merge / Adapter` |
| 典型上游 | `KVScanProcessor`、`KKVScanProcessor`、ES/HA3 召回、merge 中间结果 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`RecallResultAdapterProcessor` |
| 作用边界 | 只给已有 `BasicRecallItem` 补 ES 字段或按缺省规则删除 item，不生成新 item，不做召回截断 |

代码类型来自父类 `CommonESRecallProcessor` 的 `ProcessorType.RECALL`，但本节点业务上是召回后属性富化。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/ESItemAttrProcessor.java`
- 父类：`CommonESRecallProcessor`
- ES client 获取：`BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.ES, ...)`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 它在整张图里的位置

典型链路：

```text
recall / merge 中间结果 -> ESItemAttrProcessor -> 后续 merge / adapter
```

它适合在已有召回结果上补 ES 属性，例如按内容 id、sku id、作者 id 查询 ES 文档，把标题、图片、作者、sku 等字段补到 item。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `MaterialItems`，其中每个 `SimpleDoc` 内部带 `brBasicRecallItem`。
- 输出：第 0 个 emit 是 `MaterialItems`。
- 读 context：不读业务字段；仅经过框架通用流程。
- 写 context：不写。

输出默认复用输入 `MaterialItems` 中的 item 对象并原地补字段。只有当 `defaultValue` 中配置了 `"delete"` 且字段缺失时，输出数量才会少于输入数量。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` | string | 无 | ES client 初始化 | 从全局配置读取 ES 连接并构造 `RestHighLevelClient` |
| `indexName` / `index_name` | string | 无 | ES 请求 | 查询的 ES index |
| `idFieldName` / `id_field_name` | string | `triggerParamName`，再回退 `pkField` | ES 请求 | ES 侧 id 字段；普通字段走 `termsQuery(idFieldName, ids)`，`_id` / `doc_id` / `docId` 走 ES mget |
| `itemIdSourceField` / `item_id_source_field` | string | `recallItemId` | 输入读取 | 从 `BasicRecallItem` 的哪个字段取查询 id；可取 `recallItemId`、`subItemId`、`authorId` 或 extData 字段 |
| `fieldMapping` | map | 无 | source fetch / 结果回填 | key 是 ES 字段名，value 是目标字段名 |
| `sourceIncludes` | list | 空 | ES 请求 | 额外 fetch source 字段；`idFieldName` 和 `fieldMapping` 的 key 会自动加入 |
| `defaultValue` | map | 空 | 字段缺失处理 | key 是 `fieldMapping` 的目标字段；缺失时填默认值，值为 `"delete"` 时过滤整个 item |
| `fieldCacheConfig` / `field_cache_config` | map/bool | 开启，10 分钟，1000 条 | 字段缓存 | 字段-id 级本地缓存；可配 `enabled`、`cacheName`、`expireAfterWrite`、`maximumSize`、`initialCapacity`、`softValues` |
| `timeout` | string/int | `0` | ES 请求 | 大于 0 时写入 `SearchSourceBuilder.timeout()` |
| `esBatchSize` / `es_batch_size` | int/string | `200` | ES 请求 | 每批 terms 查询的 id 数 |
| `esReturnCount` / `es_return_count` | int/string | 当前批 id 数 | search 请求 | ES search `size`；mget 分支不生效 |
| `pkField` | string | 无 | 配置兜底 | 当前路径只作为 `idFieldName` 的回退来源；若为空会被设成 `idFieldName` |

## 真实执行逻辑

1. 父类解析 ES 公共字段，例如 `dataSource`、`indexName`、`sourceIncludes`、`fieldMapping`、`timeout`。
2. 本类解析 `idFieldName`、`itemIdSourceField`、`esBatchSize`、`esReturnCount`、`defaultValue`、`fieldCacheConfig`。
3. 从输入 `MaterialItems` 中取 `brBasicRecallItem`。
4. 按 `itemIdSourceField` 从每个 item 取查询 id，并按 id 分组。
5. 从全局配置读取 `dataSource` 对应的 ES 配置，构造 `RestHighLevelClient`。
6. 按 `esBatchSize` 分批，先查字段-id 缓存；某个 id 的所有 `fieldMapping` 字段都命中时直接回填，不请求 ES。
7. 未完整命中缓存的 id 再构造 ES 请求；普通字段走 search：

```text
termsQuery(idFieldName, 当前批 id 列表)
```

8. 如果 `idFieldName` 是 `_id`、`doc_id` 或 `docId`，则走 `MultiGetRequest`；每个 mget item 使用输入 id 作为 doc id，并设置 `routing(id)`。
9. fetch source 字段包含：`sourceIncludes`、`idFieldName`、`fieldMapping` 的所有 ES 字段。
10. 每个命中的 ES doc 找到同 id 的输入 item。
11. 按 `fieldMapping` 逐字段回填，并把每个 ES 字段按 `{esField}_{targetField}_{itemId}` 写入缓存。
12. 若字段缺失且配置了 `defaultValue`，使用默认值；默认值为 `"delete"` 时标记该 item 删除。
13. 查询成功但某个 id 没有命中 ES doc 时，也按字段缺失处理，并写入 missing 缓存。
14. ES 请求失败时，不写缓存，不应用缺失默认值，也不会因为 `"delete"` 误删整批 item。
15. 过滤被标记删除的 item 后 emit。

同一个 id 如果命中多个 ES doc，当前只处理第一个命中的 doc。同一个 id 对应多个输入 item 时，会给这些 item 都补同一份属性。

## fieldMapping

`fieldMapping` 的 key 是 ES 原始字段名，value 是目标字段名：

```json
{
  "fieldMapping": {
    "sku_id": "brSkuId",
    "author_id": "brAuthorId",
    "title": "title",
    "cover": "imgUrl"
  }
}
```

目标字段普通时写入 `item.extData[targetField]`。

目标字段命中特殊字段时写入 `BasicRecallItem` 的强类型字段：

| 目标字段 | 写入位置 |
| --- | --- |
| `brSkuId` / `brSubItemId` / `subItemId` / `skuId` / `sku` | `item.subItemId`，并刷新 `recallItemKey` |
| `brAuthorId` / `brAutohrId` / `authorId` | `item.authorId` |
| `brItemId` / `recallItemId` | `item.recallItemId`，并刷新 `recallItemKey` |
| `brSkuType` | `item.extData["brSkuType"]`，通过 `setFieldValue(brSkuType, ...)` 写入 |
| `brValueScore` / `valueScore` | `item.valueScore` |
| `brMatchScore` / `matchScore` | `item.matchScore` |
| `type` | `item.type` |
| `matchPriority` | `item.matchPriority` |
| `status` / `poolId` / `matchName` / `recallItemKey` | 对应 `BasicRecallItem` 字段 |

其他目标字段都写入 `extData`。

## defaultValue

`defaultValue` 的 key 是目标字段名，也就是 `fieldMapping` 的 value：

```json
{
  "fieldMapping": {
    "sku_id": "brSkuId",
    "author_id": "brAuthorId",
    "title": "title"
  },
  "defaultValue": {
    "brSkuId": "0",
    "brAuthorId": "delete",
    "title": ""
  }
}
```

生效规则：

- ES doc 中不存在 `fieldMapping` 的 ES 字段：视为缺失。
- ES 字段值为 `null`、空字符串、空数组：视为缺失。
- 目标字段存在默认值且不是 `"delete"`：按正常 `fieldMapping` 逻辑写入默认值。
- 目标字段默认值是 `"delete"`：过滤整个 item。
- 没有配置默认值：保持 item 原样，不写字段。

如果 ES 请求失败，不会执行缺失默认值逻辑，避免把请求异常误判成字段缺失。

## fieldCacheConfig

字段缓存默认开启，用于减少同一个节点反复按相同 id 拉相同 ES 字段。

```json
{
  "fieldCacheConfig": {
    "enabled": true,
    "cacheName": "live_attr_field_cache",
    "expireAfterWrite": 10,
    "maximumSize": 1000,
    "initialCapacity": 1000,
    "softValues": false
  }
}
```

默认值：

| 字段 | 默认值 | 说明 |
| --- | --- | --- |
| `enabled` / `enable` | `true` | 设为 `false` 时完全跳过字段缓存 |
| `cacheName` / `cache_name` | `{nodeName}_es_item_attr_field_cache` | Caffeine cache 名称 |
| `expireAfterWrite` / `expire_after_write` | `10` | 默认单位是分钟 |
| `maximumSize` / `maximum_size` | `1000` | 最大缓存条数 |
| `initialCapacity` / `initial_capacity` | `1000` | 初始容量 |
| `softValues` / `soft_values` | `false` | 是否使用软引用值 |
| `timeUnit` / `time_unit` | `MINUTES` | 可配 `SECONDS`、`MINUTES` 等 `TimeUnit` 名称 |

缓存 key 格式固定为：

```text
{ES字段名}_{目标字段名}_{查询id}
```

例如 `fieldMapping.sku_id=brSkuId` 且查询 id 是 `123` 时，缓存 key 是：

```text
sku_id_brSkuId_123
```

缓存会记录字段存在和值，也会记录“请求成功但字段缺失 / 文档缺失”的 missing 状态。只有 ES 请求成功时才会写缓存；请求失败不会写缓存，也不会触发缺省删除。

## doc id mget

当 `idFieldName` 配成 `_id`、`doc_id` 或 `docId` 时，本节点认为查询 id 就是 ES doc id，不再构造 terms search，而是构造 mget：

```text
MultiGetRequest.Item(indexName, id).routing(id)
```

mget 分支仍使用 `esBatchSize` 分批；`esReturnCount` 只对 search 分支有效。mget 中单个 item 失败时，只把该 id 标记为失败，不会对它应用 `defaultValue`；单个 doc 不存在时按字段缺失处理。

## 排序、过滤、截断

这个节点不做召回排序、曝光过滤或召回截断。

- `filterByContent`、`filterBySku`、`filterByAuthor` 等 ES 召回字段在当前路径不参与过滤。
- `matchCount` 不控制输出 item 数。
- `esReturnCount` 只控制 ES search 查询 `size`，默认等于当前批 id 数；mget 分支不使用它。
- 输出 item 顺序保持输入顺序；除非 `defaultValue` 触发 `"delete"`，否则输出数量保持不变。

## 失败和空输出

- 输入为空：记录日志并返回，不 emit 新数据。
- ES 配置缺失：抛异常，交给 `FlowProcessor` 的通用异常兜底。
- 单批 ES 请求失败：记录日志；该批 item 保持原样，不应用 `defaultValue`。
- mget 单个 item 失败：只标记该 id 失败；同批其他 id 继续处理。
- ES 查询成功但没有命中某个 id：按字段缺失处理，可能填默认值或删除 item。

## 最小可用示例

```json
{
  "id": "es_item_attr",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.ESItemAttrProcessor",
  "option": {
    "dataSource": "dataSource/es[cluster_xxx]",
    "indexName": "live_attr_index",
    "idFieldName": "live_id",
    "itemIdSourceField": "recallItemId",
    "fieldMapping": {
      "sku_id": "brSkuId",
      "author_id": "brAuthorId",
      "title": "title",
      "cover": "imgUrl"
    },
    "defaultValue": {
      "brSkuId": "0",
      "brAuthorId": "delete"
    },
    "fieldCacheConfig": {
      "expireAfterWrite": 10,
      "maximumSize": 1000
    },
    "timeout": 50,
    "esBatchSize": 200
  },
  "depends": [{ "to": "upstream_items" }],
  "emits": [{ "to": "items_with_es_attr" }]
}
```
