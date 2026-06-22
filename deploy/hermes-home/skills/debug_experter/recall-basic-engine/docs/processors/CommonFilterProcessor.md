# CommonFilterProcessor

## 一句话用途

按一个字段比较条件过滤输入的 `MaterialItems`，可过滤 trigger item，也可过滤 recall item。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 召回后过滤 / trigger 过滤 |
| 流程位置 | `MaterialItems -> CommonFilterProcessor -> MaterialItems` |
| 典型上游 | 输出 `MaterialItems<brTriggerItem>` 或 `MaterialItems<brBasicRecallItem>` 的节点 |
| 典型下游 | `KKVScanProcessor`、Merge、Adapter 或其他继续消费 `MaterialItems` 的节点 |
| 作用边界 | 只过滤已有 `SimpleDoc`，不生成新 item，不写 `ProcessContext` |

代码类型是 `CONTEXT`，但实际行为是通用 `MaterialItems` 过滤。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/common/CommonFilterProcessor.java`
- 父类：`FlowProcessor`
- 配置模型：`FilterOperationConfig`
- 比较枚举：`CompareOperationEnum`
- 输出类型：`MaterialItems`

## 它在整张图里的位置

典型链路：

```text
Trigger / Recall MaterialItems -> CommonFilterProcessor -> 下游消费节点
```

多个匿名输入会先按 depends 顺序拼成一个列表，再统一过滤。

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `MaterialItems`。
- 输出：第 0 个 emit 是过滤后的 `MaterialItems`。
- 读 context：不读。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `filterConfig.field` | string | 无 | 取字段 | 要从 trigger 或 recall item 中读取的字段名 |
| `filterConfig.value` | any | 无 | 比较 | 右侧比较值 |
| `filterConfig.operation` | enum | 无 | 比较 | `CompareOperationEnum`，如 `EQUAL`、`IN`、`NOT_IN` |
| `filterConfig.fieldMaxNum` | int | 无 | 仅解析 | 当前 `CommonFilterProcessor` 未消费 |
| `filterDataType` | int/string | 无 | 取字段 | `1` 读 `brTriggerItem`，`2` 读 `brBasicRecallItem` |

如果 `filterConfig` 或 `filterDataType` 为空，节点直接透传输入。

## 真实执行逻辑

1. `doInitProcessorConfig()` 把 `filterConfig` 反序列化为 `FilterOperationConfig`。
2. 读取 `filterDataType`，数字或字符串数字都支持。
3. `dataSetUp()` 声明所有匿名输入都是 `MaterialItems`。
4. `doProcess()` 合并所有输入的 `data()`。
5. 输入为空时 emit 原输入。
6. 没有完整过滤配置时透传输入。
7. 对每条 `SimpleDoc` 取字段值：
   - `filterDataType=1`：从 `brTriggerItem` 读。
   - `filterDataType=2`：从 `brBasicRecallItem` 读。
8. 字段不存在时该 doc 不通过过滤。
9. 调用 `filterConfig.operation.eval(fieldValue, filterConfig.value)`。
10. 输出通过过滤的 doc。

## 支持的比较操作

`CompareOperationEnum` 当前包括：

- `EQUAL`
- `GREATER_THAN`
- `LESS_THAN`
- `GREATER_EQUAL`
- `LESS_EQUAL`
- `NOT_NULL`
- `IN`
- `NOT_IN`

当前 processor 没有调用 `CompareOperationEnum.fromSymbol()`，配置中使用枚举名更稳，不要假设符号 `"="`、`">"` 一定能被 JSON 反序列化。

## 注意事项 / 已知疑点

- `filterConfig.operation` 缺失时，进入过滤阶段会触发空指针异常并交由 `FlowProcessor` 兜底。
- `filterDataType` 只能是 1 或 2；其他值会导致所有 item 都被过滤掉。
- 它只看 item 内字段，不读取 `ProcessContext` 的曝光/负反馈过滤集合。

## 最小可用示例

```json
{
  "id": "filter_recall_by_status",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.common.CommonFilterProcessor",
  "option": {
    "filterDataType": 2,
    "filterConfig": {
      "field": "status",
      "operation": "EQUAL",
      "value": "1"
    }
  },
  "depends": [{ "to": "recall_items" }],
  "emits": [{ "to": "filtered_recall_items" }]
}
```
