# FormatTransProcessor

## 一句话用途

按 `fieldMapping` 把输入 `SimpleDoc` 的字段抽取到新的 `SimpleDoc`，并把转换结果列表写入 `ProcessContext`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | 结构转换 / 转写 |
| 流程位置 | `MaterialItems -> FormatTransProcessor -> ProcessContext` |
| 典型上游 | 输出 `MaterialItems` 的 recall / trigger / 富化节点 |
| 典型下游 | 从 `ProcessContext.contextData[outputName]` 读取转换结果的节点 |
| 作用边界 | 生成转换后的 `SimpleDoc` 列表并写 context，不输出 `MaterialItems`，不请求外部服务 |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/FormatTransProcessor.java`
- 父类：`FlowProcessor`
- 工具：`DataUtils`、`LocalDocUtils`
- 输出类型：`ProcessContext`

## 它在整张图里的位置

典型链路：

```text
MaterialItems -> FormatTransProcessor -> contextData[outputName]
```

它不是常规 recall item 富化节点；下游如果继续要 `MaterialItems`，不能直接消费它的 emit。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `MaterialItems`。
- 输出：第 0 个 emit 是图级 `ProcessContext`。
- 读 context：读取图级 `ProcessContext` 用于写结果。
- 写 context：`contextData[outputName] -> List<SimpleDoc>`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `outputName` | string | `formatTransResult` | context 写入 | 转换结果写入的 context key |
| `inputType` | string | 无 | 字段抽取 | 非空时先从 `SimpleDoc` 内查找该 class 类型对象，再按路径取值 |
| `outputType` | string | 无 | 字段写入 | 非空时尝试在输出 doc 中创建或复用该 class 类型对象，再写字段 |
| `fieldMapping` | map<string,string> | 空 map | 转换 | key 是源路径，value 是目标路径 |

## 真实执行逻辑

1. `dataSetUp()` 声明输入 `MaterialItems`，输出 `ProcessContext`。
2. `doInitProcessorConfig()` 读取 `outputName`、`inputType`、`outputType`、`fieldMapping`。
3. `doProcess()` 读取第 0 个输入 `MaterialItems`。
4. 读取图级 `ProcessContext`。
5. 遍历输入 `data()`，逐条调用 `transformRow()`。
6. `transformRow()` 新建 `SimpleDoc`，复制原 doc 的 `id` 和 `type`。
7. 遍历 `fieldMapping`。
8. 先按源路径取值，取不到或值为 null 时跳过。
9. 按目标路径写入输出 doc。
10. 把转换后的 `List<SimpleDoc>` 写入 `contextData[outputName]`。
11. emit `ProcessContext`，count 为转换结果数量。

## 路径读写规则

读取源路径：

- `inputType` 非空时，先在输入 doc 的所有字段值里找 assignable class 实例，再用 `DataUtils.getValueByPath()` 取路径。
- 如果找不到指定类型对象，回退到 `LocalDocUtils.getDocProperty(doc, path)`。

写入目标路径：

- `outputType` 非空时，先在输出 doc 中找 assignable class 实例；找不到则用无参构造新建，并以类简单名小写作为字段名写入 doc。
- 写对象字段时优先反射字段，其次尝试普通 setter，再尝试 fluent setter。
- `outputType` 为空时，单级路径直接写 `SimpleDoc` 字段，多级路径会创建嵌套 `Map`。

## 注意事项 / 已知疑点

- 输入 `MaterialItems` 为空时，当前实现会访问 `temp.data()`，可能触发异常。
- `fieldMapping` 空时仍会写入一个同长度的空 `SimpleDoc` 列表。
- `outputType` 对象必须有无参构造，否则无法自动创建。
- 多级目标路径遇到已有 string 会尝试按 JSON object 解析，失败则覆盖成新 map。

## 最小可用示例

```json
{
  "id": "format_trans",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.FormatTransProcessor",
  "option": {
    "outputName": "formatTransResult",
    "fieldMapping": {
      "recallItemId": "itemId",
      "extData.title": "title"
    }
  },
  "depends": [{ "to": "recall_items" }],
  "emits": [{ "to": "format_trans_ctx" }]
}
```
