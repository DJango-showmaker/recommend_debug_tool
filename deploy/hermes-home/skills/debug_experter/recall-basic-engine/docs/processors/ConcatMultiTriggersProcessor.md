# ConcatMultiTriggersProcessor

## 一句话用途

把多路 trigger `MaterialItems` 按 depends 顺序拼成一路输出。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `多路 Trigger -> ConcatMultiTriggersProcessor -> KKVScanProcessor` |
| 典型上游 | `TriggerFetchProcessor`、`CommonUADSTriggerProcessor`、其他输出 trigger 的节点 |
| 典型下游 | `KKVScanProcessor` 或其他读取 `MaterialItems<brTriggerItem>` 的节点 |
| 作用边界 | 仅按 depends 顺序拼接 `MaterialItems`，不去重、不排序、不截断、不写 context |

代码类型是通用 `NORMAL`，但在召回链路里的业务角色是 trigger 拼接。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/ConcatMultiTriggersProcessor.java`
- 父类：`FlowProcessor`
- Config：无专用配置
- 输入/输出：`MaterialItems<brTriggerItem>`

## 它在整张图里的位置

典型链路：

```text
TriggerFetchProcessor / CommonUADSTriggerProcessor
  -> ConcatMultiTriggersProcessor
  -> KKVScanProcessor
```

它只做拼接，不理解 trigger 语义。

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `MaterialItems`。
- 输出：第 0 个 emit 是拼接后的 `MaterialItems`。
- 读 context：不读。
- 写 context：不写。

## option 字段

当前实现没有读取任何业务 option。

可以写：

```json
"option": {}
```

## 真实执行逻辑

1. `dataSetUp()` 将所有匿名依赖声明为 `MaterialItems`。
2. `doProcess()` 从第 0 个依赖开始顺序读取。
3. 如果某路输入非空，把其中 `data()` 全部追加到结果 list。
4. 输出一个新的 `MaterialItems`。

## 它不会做什么

- 不去重。
- 不排序。
- 不截断。
- 不按 `triggerType` 分组。
- 不写 `ProcessContext`。
- 不检查输入是否一定是 trigger。

## 顺序影响

depends 顺序就是拼接顺序。下游 `KKVScanProcessor` 可能因 key 查询顺序和去重逻辑保留先出现的 item，因此这里的顺序可能间接影响最终召回结果。

## 注意事项

- 只支持匿名依赖；当前代码没有 named dependency 分支。
- 如果某个输入为 null，会跳过；如果输入是空 `MaterialItems`，结果中也不会新增数据。

## 最小可用示例

```json
{
  "id": "sku-trigger-concat",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.ConcatMultiTriggersProcessor",
  "option": {},
  "depends": [
    { "to": "view-sku-trigger" },
    { "to": "cart-sku-trigger" },
    { "to": "order-sku-trigger" }
  ],
  "emits": [{ "to": "sku-seed-trigger" }]
}
```
