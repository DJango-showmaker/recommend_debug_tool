# JimDB 属性与转换 Invoker

## 一句话用途

解释在普通 JimDB 召回之外，processor 如何通过 JimDB 做属性富化、内容扩展和 trigger 维度转换。

## 覆盖范围

| Invoker | 入口 processor | 输出 |
| --- | --- | --- |
| `CommonJimDBItemAttrInvoker` | `MultiSourceItemAttrProcessor` | 原地补充 `BasicRecallItem.extData` |
| `ContentExpandAttrJimDBInvoker` | `ContentExpandAttrRecallProcessor` | 根据已有 item 扩展出新的 `BasicRecallItem` |
| `TransTriggerDimensionJimDBInvoker` | `Cid3ToSkuTransProcessor` 等维度转换类节点 | 把一种 trigger 转成另一种 trigger |

普通 KV / KKV / Trigger JimDB 召回见 [`JimDB召回Invoker`](JimDB召回Invoker.md)。

## CommonJimDBItemAttrInvoker

### 配置来源

`MultiSourceItemAttrProcessor` 在 `multi_source_item_attr_config.itemAttrSourceType=JIMDB` 时使用本 invoker。

关键配置来自：

```text
multi_source_item_attr_config.jimDBSourceConfig
```

其中：

- `jimKeyPattern`：按 item id 和 request context 拼 JimDB key。
- `jimValuePattern`：解析 JimDB value。
- `cacheConfig`：在每个 `ItemFeatureListConfig` 上配置时启用 id 级缓存。

### key 构造

`buildItemJimKeys()` 会先用 `StringUtils.findReplaceIndex()` 找出 `jimKeyPattern` 占位符，再调用：

```text
StringFormatUtils.simpleFormat(pattern, template, itemId, requestContext)
```

占位符语义：

- `{itemId}` 使用当前 item id。
- 其他占位符从 `ProcessContext.contextData` 读取。
- 找不到值时保留 `{xxx}` 原样，不替换为空。

最终 key 会 `distinct()` 去重。

### 请求和解析

`doInvoke()` 从全局配置里按 `dataSource` 读取 `JimDbConfig`，创建 `Cluster` client。

每批请求执行 `mGet(keys)`，再按 `itemIds` 和返回列表下标拼成：

```text
itemId -> jimValue
```

`jimValuePattern` 会通过 `JimUtils.parseValuePattern()` 解析，并强制 `rowSep=null`。这说明属性 value 只支持单行结构；如果配置成多行格式，会记录 warn 并跳过解析。

解析成功后，把 `SimpleDoc.innerData` 和 `extData` 合并成：

```text
itemId -> Map<String, Object>
```

最后 processor 按 id 写回所有匹配的 `BasicRecallItem.extData`。

## ContentExpandAttrJimDBInvoker

这个 invoker 继承 `CommonJimDBInvoker`，但它的输入 key 来自已有 `BasicRecallItem`，不是新的 trigger。

### 源 item 关系

`getContextDataItems()` 返回上游 recallItems。`addSourceValue()` 会把 JimDB key 和源 item 存入：

```text
basicInvokeParam.recallItemSourceMap[key] = source BasicRecallItem
```

后续解析每个 JimDB value row 时，会基于源 item 生成一个新 item。

### 新 item 字段

`convertFromRow()` 构造的新 item 大致是：

| 字段 | 来源 |
| --- | --- |
| `recallItemId` | 源 item 的 `recallItemId` |
| `recallItemKey` | `sourceRecallItemId + "_" + doc.id` |
| `subItemId` | 当前 JimDB row 的 id |
| `authorId` | row 的 `brAuthorId`，取不到用源 item authorId |
| `poolId` | 源 item poolId |
| `valueScore` / `matchScore` | row 的 `brValueScore`，取不到用源 item 分数 |
| `type` | 源 item type |
| `triggerItem` | 源 item triggerItem |

如果 `needDupExtData=true`，会把源 item 的 `extData` 复制到新 item。

### 排序、去重和截断

- 每个 JimDB key 内按 `sourceId_docId` 去重。
- `recallSortStrategy=random` 时，先从 value rows 中随机选 `triggerCountPerKey` 条。
- `recallSortStrategy=rank` 时，局部截断前调用 `Collections.sort(items)`。
- 全局阶段按 `recallItemKey` 去重。
- `matchCount > 0` 时做总截断；`sortDirection=asc/desc` 只在 `rank` 路径下显式影响排序。

这里的局部 rank 仍受 `BasicRecallItem.compareTo()` 的自然排序影响，使用前要和 [`代码行为疑点清单`](../utils/代码行为疑点清单.md) 中的 KKV rank 问题一起确认。

## TransTriggerDimensionJimDBInvoker

这个 invoker 继承 `CommonKKVJimDBInvoker`，但输出是 `TriggerItem`，不是 `BasicRecallItem`。

常见用途是：

```text
原 trigger -> JimDB KKV 查询 -> 新维度 trigger
```

每个 key 的 value row 转成：

| TriggerItem 字段 | 来源 |
| --- | --- |
| `jimKey` | 当前 JimDB key |
| `triggerKey` | valuePattern 的 id 字段 |
| `type` | invoker type |
| `triggerType` | invoker triggerType |
| `poolId` | 源 trigger poolId，取不到用 source 中 `poolIdKey` |
| `triggerScore` | 源 trigger score |

排序和截断：

- key 内先按 `triggerKey` 去重。
- `triggerCount > 0` 时进入总截断。
- `triggerSortStrategy=random`：全局随机抽 N 条。
- `triggerSortStrategy=rank`：代码意图是按 `triggerScore` 排序，`sortDirection=asc/desc` 生效。
- 其他策略：按原顺序取前 N。

## 注意事项

- `CommonJimDBItemAttrInvoker` 的 `{xxx}` 占位符找不到时会保留原样，和普通 JimDB 召回里常见的空字符串替换不同。
- JimDB 属性 value 强制单行；多行 valuePattern 不会按多条属性解析。
- `ContentExpandAttrJimDBInvoker` 会生成新 item，`CommonJimDBItemAttrInvoker` 只补原 item。
- `TransTriggerDimensionJimDBInvoker` 输出 trigger，后面通常还要接 KKV / ES 等召回节点。
- `TransTriggerDimensionJimDBInvoker` 的 `rank` 分支当前在按 `sortDirection` 排序前，先对 `SimpleDoc` 做了一次 `(TriggerItem)` 强转排序；这条路径有运行时异常风险，见 [`代码行为疑点清单`](../utils/代码行为疑点清单.md)。
