# CommonRenameProcessor

## 一句话用途

按配置把输入 `SimpleDoc` 上的字段重命名：复制到新字段后删除旧字段。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | 结构转换 / 转写 |
| 流程位置 | `MaterialItems -> CommonRenameProcessor -> MaterialItems` |
| 典型上游 | 输出 `MaterialItems` 的 trigger / recall / 富化节点 |
| 典型下游 | 继续读取新字段名的下游节点 |
| 作用边界 | 只改 `SimpleDoc` 顶层字段名，不改 `BasicRecallItem.extData`，不写 context |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/CommonRenameProcessor.java`
- 父类：`FlowProcessor`
- 输入/输出：`MaterialItems`

## 它在整张图里的位置

典型链路：

```text
MaterialItems -> CommonRenameProcessor -> 下游消费节点
```

## 输入 / 输出 / context

- `dataSetUp()` 声明 named dependency 0 为 `ProcessContext`，named emit 0 为 `MaterialItems`。
- `doProcess()` 实际读取 anonymous input 0，类型是 `MaterialItems`。
- 输出：第 0 个 emit 是原输入 items。
- 读 context：不读。
- 写 context：不写。

## 当前真正生效的 option 字段

option 本身是字段重命名 map：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| 任意 `oldField: newField` | map<string,string> | 无 | doc 转写 | 如果 `SimpleDoc[oldField] != null`，写入 `newField` 并删除 `oldField` |

`config()` 先把原始 option 当成字符串 JSON 解析；如果解析失败，则在 `doInitProcessorConfig()` 中使用已解析的 processorConfig map。

## 真实执行逻辑

1. `config()` 把 `originOption` 强转为字符串，并尝试按 JSON map 解析。
2. `doInitProcessorConfig()` 在 `renameConfig` 仍为空时用 processorConfig 作为 rename map。
3. `doProcess()` 读取第 0 个 anonymous `MaterialItems`。
4. 对每条 `SimpleDoc` 遍历 rename map。
5. 旧字段存在且值非空时，把值写入新字段。
6. 删除旧字段。
7. emit 原 items。

## 注意事项 / 已知疑点

- `config()` 先强转 `originOption` 为 `String`，如果图直接传 map，可能在 config 阶段失败。
- `dataSetUp()` 声明 named `ProcessContext`，但 `doProcess()` 读取 anonymous `MaterialItems`，存在接图契约不一致风险。
- 如果输入 `items` 为 null，`items.data()` 或 `items.getOutputCount()` 会触发异常。
- 只处理 `SimpleDoc` 顶层字段；不会进入 `brBasicRecallItem` 或 `brTriggerItem` 内部对象。

## 最小可用示例

```json
{
  "id": "rename_doc_field",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.CommonRenameProcessor",
  "option": {
    "old_field": "new_field"
  },
  "depends": [{ "to": "items" }],
  "emits": [{ "to": "renamed_items" }]
}
```
