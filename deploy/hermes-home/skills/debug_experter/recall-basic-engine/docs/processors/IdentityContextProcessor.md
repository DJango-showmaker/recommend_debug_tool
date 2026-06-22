# IdentityContextProcessor

## 一句话用途

把第 0 个 `ProcessContext` 输入原样输出，作为最轻量的 context 透传节点。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.NORMAL` |
| 业务阶段 | 结构转换 / 桥接 |
| 流程位置 | `ProcessContext -> IdentityContextProcessor -> ProcessContext` |
| 典型上游 | `RequestAnalysisProcessor` 或任意 context 准备节点 |
| 典型下游 | 需要一个新的 emit 名称继续接图的节点 |
| 作用边界 | 原样透传第 0 个 context，不写字段，不做校验 |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/common/IdentityContextProcessor.java`
- 父类：`FlowProcessor`
- 输出类型：`ProcessContext`

## 输入 / 输出 / context

- 输入：所有匿名依赖都声明为 `ProcessContext`。
- 输出：第 0 个 emit 是第 0 个匿名依赖的 `ProcessContext`。
- 读 context：第 0 个匿名依赖。
- 写 context：不写。

## 当前真正生效的 option 字段

当前实现没有读取业务 option。`config()` 只透传原始 option。

## 真实执行逻辑

1. `dataSetUp()` 声明所有匿名依赖为 `ProcessContext`。
2. `doProcess()` 读取 `vertex.getAnonymousDependency(0).getTarget().getValue()`。
3. emit 这个 context。

## 注意事项

- 只透传第 0 个输入；多余 depends 只起顺序作用。
- 和 `ContextWithDependencyProcessor` 不同，它不读取 graph context。

## 最小可用示例

```json
{
  "id": "identity_ctx",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.common.IdentityContextProcessor",
  "option": {},
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "identity_ctx" }]
}
```
