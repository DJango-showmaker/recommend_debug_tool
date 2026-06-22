# WithDependencyProcessor

## 一句话用途

作为只依赖上游执行顺序的占位节点，等待多个 `MaterialItems` 依赖完成后输出空 `MaterialItems`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | 结构转换 / 桥接 |
| 流程位置 | `任意 MaterialItems 依赖 -> WithDependencyProcessor -> 顺序屏障输出` |
| 典型上游 | 需要被等待的 recall / trigger / 富化节点 |
| 典型下游 | 只需要顺序屏障或空输入的节点 |
| 作用边界 | 不读取输入内容，固定输出空 `MaterialItems` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/WithDependencyProcessor.java`
- 父类：`FlowProcessor`
- 输出类型：`MaterialItems`

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `MaterialItems`。
- 输出：第 0 个 emit 是空 `MaterialItems`。
- 读 context：不读。
- 写 context：不写。

## 当前真正生效的 option 字段

当前实现没有读取业务 option。

## 真实执行逻辑

1. `dataSetUp()` 声明所有匿名依赖为 `MaterialItems`。
2. `doProcess()` 不读取任何输入 payload。
3. 输出 `new MaterialItems(Collections.emptyList())`，count 为 0。

## 注意事项

- 这是顺序屏障，不是拼接节点。
- 上游输出不会进入下游。

## 最小可用示例

```json
{
  "id": "wait_recall_done",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.WithDependencyProcessor",
  "option": {},
  "depends": [
    { "to": "recall_a" },
    { "to": "recall_b" }
  ],
  "emits": [{ "to": "wait_recall_done" }]
}
```
