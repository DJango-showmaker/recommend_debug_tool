# WithContextDependencyProcessor

## 一句话用途

等待一个或多个 `ProcessContext` 依赖完成，并把第 0 个输入 `ProcessContext` 原样透传。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | 结构转换 / 桥接 |
| 流程位置 | `ProcessContext 依赖 -> WithContextDependencyProcessor -> ProcessContext` |
| 典型上游 | `RequestAnalysisProcessor` 或多个 context 准备节点 |
| 典型下游 | 需要等待这些 context 节点完成的 trigger / recall 节点 |
| 作用边界 | 透传第 0 个 `ProcessContext`，不合并 context，不写新字段 |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/WithContextDependencyProcessor.java`
- 父类：`FlowProcessor`
- 输出类型：`ProcessContext`

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `ProcessContext`。
- 输出：第 0 个 emit 是第 0 个输入 `ProcessContext`。
- 读 context：只读第 0 个匿名输入。
- 写 context：不写。

## 当前真正生效的 option 字段

当前实现没有读取业务 option。

## 真实执行逻辑

1. `dataSetUp()` 声明所有匿名依赖为 `ProcessContext`。
2. `doProcess()` 读取第 0 个 anonymous `ProcessContext`。
3. 原样 emit。

## 注意事项

- 多个 depends 只是顺序依赖；输出只来自第 0 个输入。
- 如果第 0 个输入为空，会 emit 空值或交给框架兜底。

## 最小可用示例

```json
{
  "id": "ctx_after_filters",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.WithContextDependencyProcessor",
  "option": {},
  "depends": [
    { "to": "process_ctx" },
    { "to": "blacklist_filter_ctx" }
  ],
  "emits": [{ "to": "ctx_after_filters" }]
}
```
