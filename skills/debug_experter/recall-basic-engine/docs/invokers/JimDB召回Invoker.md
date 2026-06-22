# JimDB 召回 Invoker

## 一句话用途

解释 `TriggerFetchProcessor`、`KVScanProcessor`、`KKVScanProcessor` 这几类 JimDB 节点共用的请求、解析、过滤、排序和截断规则。

## 代码定位

- 调用底座：`src/main/java/com/jd/gie/content/recall/basic/operator/third/AbstractInvoker.java`
- 公共 processor 父类：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/DefaultJimDBRecallProcessor.java`
- Trigger 父类：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/DefaultGeneralTriggerProcessor.java`
- 默认 trigger invoker：`src/main/java/com/jd/gie/content/recall/basic/operator/third/DefaultGeneralTriggerInvoker.java`
- Trigger invoker：`src/main/java/com/jd/gie/content/recall/basic/operator/third/TriggerFetchInvoker.java`
- KV invoker：`src/main/java/com/jd/gie/content/recall/basic/operator/third/CommonKVJimDBInvoker.java`
- KKV invoker：`src/main/java/com/jd/gie/content/recall/basic/operator/third/CommonKKVJimDBInvoker.java`
- 公共 invoker：`src/main/java/com/jd/gie/content/recall/basic/operator/third/CommonJimDBInvoker.java`
- 参数对象：`BasicRecallInvokeParam`

## 被哪些 processor 使用

- `TriggerFetchProcessor`
- `DefaultGeneralTriggerProcessor` 及部分子类
- `KVScanProcessor`
- `KKVScanProcessor`
- `CommonExposureJimDBFetchProcessor`
- `ContentExposureJimDBFetchProcessor`
- `UserJimdbInterest`

不同 processor 读入的字段不完全一样，但最终大多落到 `CommonRecallConfig` 和 `BasicRecallInvokeParam`。

## 覆盖的 invoker 类

| Invoker | 说明 |
| --- | --- |
| `AbstractInvoker` | 本地 operator invoker 调用底座，普通 JimDB invoker 通过它执行 parse / invoke / response 链路 |
| `CommonJimDBInvoker` | JimDB key 构造、mGet/hGetAll、value 解析公共逻辑 |
| `TriggerFetchInvoker` | JimDB value 转 `TriggerItem` |
| `DefaultGeneralTriggerInvoker` | 默认 trigger 拉取分支，行为与 trigger JimDB 链路一致 |
| `CommonKVJimDBInvoker` | 固定 key KV 召回，输出 `BasicRecallItem` |
| `CommonKKVJimDBInvoker` | trigger 驱动 KKV 扩召回，输出 `BasicRecallItem` |

JimDB 属性补充、内容扩展和 trigger 维度转换见 [`JimDB属性与转换Invoker`](JimDB属性与转换Invoker.md)。

## 配置传递链路

典型链路是：

```text
option
  -> DefaultJimDBRecallProcessor.doInitProcessorConfig()
  -> CommonRecallConfig
  -> buildInvokerParam()
  -> BasicRecallInvokeParam
  -> CommonJimDBInvoker.requestParse()
  -> mGet / hGetAll
  -> value parse
  -> TriggerFetchInvoker / CommonKVJimDBInvoker / CommonKKVJimDBInvoker.responseProcess()
```

字段是否“生效”，要看它有没有走到后面的 invoker 或 util。

## 请求构造

### 数据源

`dataSource` 默认直接作为 JimDB 数据源 key。若配置 `dataSourceParamName`，运行时会先从 `ProcessContext` 读取动态数据源，取不到才回退 `dataSource`。

### key 模板

`keyPattern` 会被解析出 `{xxx}` 占位符，然后用请求上下文、trigger、row source 等值替换。

若配置 `keyPatternParamName`，会先从 `ProcessContext` 读取动态模板，取不到才使用静态 `keyPattern`。

普通 KV/Trigger 路径主要从 `ProcessContext` 取值；KKV 路径还会从上游 `TriggerItem` 取：

- `{brTriggerId}` -> `triggerItem.triggerKey`
- `{pool_id}` 或自定义 `poolIdKey` -> trigger 的 poolId，取不到再读 `ProcessContext`
- trigger 的 `generalKeys`

占位符找不到时，当前实现通常替换为空字符串，而不是直接报错。

### shard

`shardNum > 0` 时，最终 key 会自动扩展为：

```text
key_0
key_1
...
key_{shardNum-1}
```

`randomShardNum > 0 && randomShardNum < shardNum` 时，只随机抽部分 shard 查询。这个随机只影响请求 key 集合，不会自动改变 `matchCount` 的语义。

### batch 和 timeout

`batchSize > 0` 时会分批并发 mGet。`timeout` 会传给 invoker 的批量等待逻辑；部分 processor 还可能在 `FlowProcessor` 层开启异步超时。

`timeout < 0` 时批量任务直接返回空结果。

## value 解析

`valuePattern` 决定 JimDB value 如何拆成 `SimpleDoc`。

常见形式：

```text
brItemId:brValueScore,brAuthorId,cid3,sku,tag;
brTriggerId:;
```

字段缺失时：

- `IgnoreFormatMissingValue=false`：格式不满足时可能丢弃记录或抛出解析异常。
- `IgnoreFormatMissingValue=true`：尽量保留已有字段。

`jimValueType` 当前支持区分 `string` 和 `hash`；公共 `CommonJimDBInvoker` 中 `zset` 路径未实现。

## TriggerFetchInvoker

`TriggerFetchInvoker` 把 JimDB value 转成 `TriggerItem`。

输出字段来源：

| TriggerItem 字段 | 来源 |
| --- | --- |
| `triggerKey` | valuePattern 中的 id 字段，通常是 `brTriggerId` |
| `triggerScore` | `brTriggerScore` |
| `timeStamp` | `brTriggerTS` |
| `poolId` | key source 中的 `poolIdKey`，默认 `pool_id` |
| `triggerType` | option 中的 `triggerType` |
| `type` | invoker 的 `type` |

去重和截断：

- 每个 key 内先按 `triggerKey` 去重。
- `triggerCount > 0` 时做全局 trigger 截断。
- `triggerSortStrategy=rank` 时，截断前按 `triggerScore` 排序。
- `sortDirection=asc` 时低分在前，`desc` 或未配时高分在前。

`triggerCount` 是整个输出的总上限，不是每个 shard 或每个 key 的局部上限。

## CommonKVJimDBInvoker

`CommonKVJimDBInvoker` 把固定 key 的 JimDB value 转成 `BasicRecallItem`。

主要行为：

1. 逐 key 解析 value。
2. 每条 value 转成 `BasicRecallItem`。
3. 调用 `ExposureUtils.filter()` 做曝光/负反馈过滤。
4. 汇总所有 key 结果。
5. 做全局去重。
6. 如 `recallSortStrategy=random`，先打乱。
7. 如 `matchCount > 0` 且超过上限，按 `recallSortStrategy` / `sortDirection` 排序后截断。

`matchCount` 是所有 key 合并后的总上限。

## CommonKKVJimDBInvoker

`CommonKKVJimDBInvoker` 以 trigger 列表作为 key 构造输入，把每个 trigger 扩召回成 `BasicRecallItem`。

### 每 key 局部处理

每个 key 内先解析 value，再构造 recall item，然后过滤。

若配置 `triggerPerKeyDetailConfig.segments`，优先使用分段规则。

否则如果 `triggerCountPerKey > 0` 且当前 key 结果数达到上限：

- `triggerCountPerKeySortStrategy=random`：随机采样。
- `triggerCountPerKeySortStrategy=rank`：`Collections.sort(items)` 后取前 N。
- 未配策略时：若 `recallSortStrategy=rank`，先排序再取前 N；否则保持原顺序取前 N。

当前 `BasicRecallItem.compareTo()` 的自然排序是按 `matchScore` 升序，因此局部 `rank` 路径更接近“低分优先取前 N”。这和通常“高分优先”的直觉不同。

### 全局处理

所有 key 的结果汇总后，会：

- 按 `recallItemKey` 去重。
- `matchCount > 0` 时做总截断。
- `recallSortStrategy=rank` 时支持 `sortDirection=asc`、`desc`、`groupBySumDesc`、`snake`。

### trigger 补字段

如果 value 中没有 `brSubItemId`，且 trigger 类型是 `SKU`，会用 `triggerKey` 补 `subItemId`。

如果 trigger 类型是 `AUTHOR`，会用 `triggerKey` 补 `authorId`。

## 过滤

KV 和 KKV 召回都会走 `ExposureUtils.filter()`。

默认值来自 `DefaultJimDBRecallProcessor`：

| 字段 | 默认值 |
| --- | --- |
| `filterByContent` | `true` |
| `filterBySku` | `true` |
| `filterByAuthor` | `false` |
| `filterContextData` | `true` |

这意味着：只要上游 context 准备节点已经把过滤集合写进 `ProcessContext`，即使当前 recall option 没显式写过滤字段，也可能发生过滤。

## 输出补充

`rowConfig` 会补进每条 `BasicRecallItem.extData`。

`extraFields` 会从解析出的 doc、source 或 rowSource 中挑字段写到 `extData`。

`outputDefaultExtraFields=true` 在没有显式 `extraFields` 时更关键，会尝试输出默认可见字段。

`matchName`、`matchPriority` 写入 `BasicRecallItem`，主要供 Merge 和 Adapter 使用。

## 注意事项

- `matchCount`、`triggerCount`、`triggerCountPerKey` 的作用域不同，不能混用。
- `keyPattern` 占位符缺失通常变空字符串，容易造成查错 key 但不报错。
- `filterByContent` 和 `filterBySku` 默认开启。
- KKV 的局部 `rank` 截断当前是自然排序取前 N，实际表现偏低分优先。
- `CommonJimDBInvoker.getZSetTypedSourceMatchDocs()` 当前未实现；不要把 `jimValueType=zset` 当作通用召回能力。
