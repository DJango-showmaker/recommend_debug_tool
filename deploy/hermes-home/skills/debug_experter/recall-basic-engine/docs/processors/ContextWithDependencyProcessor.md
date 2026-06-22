# ContextWithDependencyProcessor

## 一句话用途

等待若干 `ProcessContext` 依赖完成后，不取边上的输入 payload，而是直接输出图级 `ProcessContext`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | 结构转换 / 桥接 |
| 流程位置 | `context准备节点 -> ContextWithDependencyProcessor -> ProcessContext` |
| 典型上游 | 需要被等待的 context 准备节点 |
| 典型下游 | 继续依赖统一图级 context 的节点 |
| 作用边界 | 输出 `vertex.getGraphContext(ProcessContext.class)`，不消费输入内容，不写新字段 |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/ContextWithDependencyProcessor.java`
- 父类：`FlowProcessor`
- 输出类型：`ProcessContext`

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `ProcessContext`，但 `doProcess()` 不读取这些输入。
- 输出：第 0 个 emit 是图级 `ProcessContext`。
- 读 context：`vertex.getGraphContext(ProcessContext.class)`。
- 写 context：不写。

## 当前真正生效的 option 字段

当前实现没有读取业务 option。

## 真实执行逻辑

1. `dataSetUp()` 声明所有匿名依赖为 `ProcessContext`。
2. `doProcess()` 直接读取图级 `ProcessContext`。
3. emit 该 context。

## 和 WithContextDependencyProcessor 的区别

- `WithContextDependencyProcessor` 输出第 0 个输入 `ProcessContext`。
- `ContextWithDependencyProcessor` 忽略输入 payload，输出 graph context。

## 最小可用示例

```json
{
  "id": "graph_ctx_after_filters",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.ContextWithDependencyProcessor",
  "option": {},
  "depends": [
    { "to": "blacklist_filter_ctx" },
    { "to": "negative_feedback_ctx" }
  ],
  "emits": [{ "to": "graph_ctx_after_filters" }]
}
```
