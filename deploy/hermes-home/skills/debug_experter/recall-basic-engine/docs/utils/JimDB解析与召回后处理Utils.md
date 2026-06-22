# JimDB 解析与召回后处理 Utils

## 一句话用途

解释 JimDB valuePattern 解析、召回结果 extData 补充、trigger context 解析和分数后处理这些跨 processor 共用的工具。

## 覆盖类

- `JimUtils`
- `JimInvokeResultParseUtils`
- `ScorerUtils`
- `TriggerUtils`

过滤行为见 [`过滤模型说明`](过滤模型说明.md)，JimDB invoker 主流程见 [`../invokers/JimDB召回Invoker.md`](../invokers/JimDB召回Invoker.md)。

## JimUtils

`parseValuePattern(pattern)` 把配置里的 `valuePattern` 转成 `JimDBValuePatternFormat`。

典型输入：

```text
brItemId:brValueScore,brAuthorId,cid3,sku,tag;
```

解析规则：

- 第一个 `:` 前是 id 字段名。
- 最后一个字符如果不是字母、数字、下划线，则认为是 rowSep。
- 字段分隔符取 fieldsPart 中第一个非字母、数字、下划线字符；没有则默认 `,`。
- 没有 `:` 时，表示没有单独 id 字段，全部按字段列解析。
- 空 pattern 返回 null。

因此 valuePattern 的分隔符不是固定逗号；只要字段区第一个特殊字符变了，fieldSep 就会跟着变。

## JimInvokeResultParseUtils

### extraFields

`FillRecallItemExtraInfo()` 的优先级：

1. 如果 `extraFields` 非空，只输出指定字段。
2. 每个字段先从当前 `SimpleDoc` 取。
3. 取不到再从 `rowSource` 取。
4. 再取不到从 `basicInvokeParam.source` 取。
5. 仍取不到写空字符串。

字段名会尝试通过 `FieldNameEnumUtils.getFieldName()` 转成本地枚举名，转不到才用原字符串。

### 默认 extData

如果没配 `extraFields`，只有在下面条件满足时才输出默认字段：

- `outputDefaultExtraFields=true`
- 或 trace debug 开启

默认输出会合并：

- `doc.data()`，key 使用枚举 name。
- `doc.extData`
- `invokeParam.source`
- `rowSource`
- `dataSource`

### rowConfig

`patchRecallConfigValue()` 会把 `rowConfig` 直接 putAll 到 `BasicRecallItem.extData`。同名字段会覆盖已有 extData。

## ScorerUtils

### transItemMatchScore

`transItemMatchScore(scoreCompiledExpr, processContext, items)` 用 MVEL 重写 `BasicRecallItem.matchScore`。

执行上下文里会放：

```text
item = 当前 BasicRecallItem
```

并通过 `MvelHelper.createMvelContext()` 合并请求上下文。表达式为空时不处理。

### groupByIdAndSumValueScoreSort

这条路径用于 `groupBySumDesc` 这类排序：

1. 按 `recallItemId` 分组。
2. 每组求 `valueScore` 总和。
3. 取组内第一条 item，把总和写入 `rankScore`。
4. 按 `rankScore` 倒序排序。

没有 `recallItemId` 的 item 会被过滤掉。

## TriggerUtils

`parseContextTrigger(triggerParam, processContext)` 有两种路径：

1. 先从 context 取 `triggerParam`。
2. 如果值是 List，且第一个元素是 `SimpleDoc`，会从每个 doc 的 `"triggeritem"` 字段取 `TriggerItem`。
3. 其他 List 会直接返回空列表。
4. 如果不是 List，回退到字符串解析。

字符串格式是：

```text
triggerKey,triggerScore,triggerName,triggerType;triggerKey2,...
```

字段规则：

- 第 1 列：`triggerKey`
- 第 2 列：`triggerScore`，默认 1.0
- 第 3 列：`triggerName`
- 第 4 列：`triggerType`

字符串为空时返回空列表，并在 trace debug 中记录 trigger empty。

## 注意事项

- `JimUtils` 用“第一个特殊字符”推断 fieldSep，valuePattern 中字段名不要混入意外符号。
- `extraFields` 非空时不会输出默认字段；想带全量调试字段需要 `outputDefaultExtraFields=true` 或 trace debug。
- `rowConfig` 是覆盖式 putAll，适合写整路固定标签，但同名字段会覆盖召回解析结果。
- `TriggerUtils.parseContextTrigger()` 对原生 `List<TriggerItem>` 并不直接支持；它只识别 `List<SimpleDoc>`。
