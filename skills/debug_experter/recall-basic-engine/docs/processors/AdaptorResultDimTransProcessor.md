# AdaptorResultDimTransProcessor

## 一句话用途

把 Adapter 输出的 `RecallItem` 按某个 ext 字段拆成多条结果，并把拆出的值拼进 `itemKey`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.ADAPTOR` |
| 业务阶段 | 出口适配 / 结果维度展开 |
| 流程位置 | `RecallResultAdapterProcessor -> AdaptorResultDimTransProcessor -> basic_recall_result` |
| 典型上游 | `RecallResultAdapterProcessor` 输出的 `List<RecallItem>` |
| 典型下游 | 图最终输出 |
| 作用边界 | 只展开最终 `RecallItem`，不再读取内部 `BasicRecallItem` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/common/AdaptorResultDimTransProcessor.java`
- 父类：`AbstractSimpleDataProcessor`
- 输入：注解依赖 `adaptor_result`
- 输出：注解 emit `basic_recall_result`

## 它在整张图里的位置

典型链路：

```text
adaptor_result -> AdaptorResultDimTransProcessor -> basic_recall_result
```

适合把一个召回结果按 SKU、skey 等 ext 字段拆成多个最终 item。

## 输入 / 输出 / context

- 输入：`@Depend(name = "adaptor_result", type = List.class)`，值类型是 `List<RecallItem>`。
- 输出：`@Emit(name = "basic_recall_result", type = List.class)`。
- 读 context：不读。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `<nodeName>.skey` | string | 无 | 结果展开 | 指定从 `RecallItem.extInfo` 哪个字段读取要拆分的维度 |

注意读取方式是：

```text
processorConfig.get(vertex.getName()).get("skey")
```

也就是说 option 需要按节点名再包一层。

## 真实执行逻辑

1. `doInitProcessorConfig()` 从 `processorConfig[vertexName]["skey"]` 读取字段名。
2. `doProcess()` 读取 `adaptor_result`。
3. 输入为空时原样 emit。
4. 遍历每个 `RecallItem`。
5. 从 `item.extInfo[sKeyFieldName]` 读取字符串。
6. 尝试把字符串解析为 JSON list；失败则当作单值 list。
7. 对 list 中每个值 clone 一份 `RecallItem`。
8. 新 itemKey 设置为 `原 itemId + "_" + 当前值`。
9. `extInfo[sKeyFieldName]` 改成当前值。
10. 输出展开后的列表。

## 注意事项 / 已知疑点

- `extInfo` 为空时，`o.getExtInfo().get(...)` 可能触发异常。
- 如果指定字段不存在，该 item 会被丢弃，不会原样保留。
- 输入为空时走注解式 `outputData.emit()`；非空时走 `emitOutputData()`，两条输出路径不完全一致。

## 最小可用示例

```json
{
  "id": "adaptor_result_dim_trans",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.common.AdaptorResultDimTransProcessor",
  "option": {
    "adaptor_result_dim_trans": {
      "skey": "skuIds"
    }
  },
  "depends": [{ "to": "adaptor_result" }],
  "emits": [{ "to": "basic_recall_result" }]
}
```
