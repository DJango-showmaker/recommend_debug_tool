# CommonConditionProcessor

## 一句话用途

把 option 中的条件表达式按 MVEL 执行，输出一个 `Boolean`，用于图里做条件判断或分支控制。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 过滤数据 / 上下文准备 |
| 流程位置 | `process_ctx -> CommonConditionProcessor -> 条件消费节点` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | 需要 `Boolean` 条件结果的图节点 |
| 作用边界 | 只计算并 emit 布尔值，不写 `ProcessContext`，不生成业务 item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/CommonConditionProcessor.java`
- 父类：`FlowProcessor`
- 表达式引擎：MVEL
- 输出类型：`Boolean`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> CommonConditionProcessor -> 条件分支
```

它不是过滤集合准备节点，而是把运行时上下文转成一个布尔判断结果。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖声明为 `ProcessContext`。
- 输出：第 0 个 emit 是 `Boolean`。
- 读 context：通过 `ProcessContextUtil.getValueFromProcessContext()` 和 `MvelHelper.createMvelContext()` 读取请求/上下文字段。
- 写 context：不写。

## 当前真正生效的 option 字段

这个节点的 option 不是常规 JSON 字段表，而是一个字符串：

| option 形态 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- |
| MVEL 表达式字符串 | 无 | `doProcess()` | 直接作为条件表达式执行 |
| DUCC key 字符串 | 无 | `config()` | 如果能从 DUCC 取到 map，则读取其中 `cond` 作为表达式 |

`config()` 会把 `originOption` 强转为 `String`，所以不要传 object option。

## 真实执行逻辑

1. `config()` 将原始 option 当成字符串。
2. 尝试用该字符串作为 DUCC key 读取配置。
3. 如果 DUCC 配置存在，取 `duccConfig["cond"]`；否则把原字符串当成条件表达式。
4. `dataSetUp()` 声明输入 `ProcessContext`、输出 `Boolean`。
5. `doProcess()` 从图级 context 取 `ProcessContext`。
6. 先尝试把条件字符串当作 context key 读取；如果读到值，则用该值作为真正 MVEL 表达式。
7. 构造 MVEL context 并执行表达式。
8. 结果是 `Boolean` 时原样输出；其他类型或异常时输出 `false`。

## 注意事项 / 已知疑点

- `originOption` 不是字符串会在 `config()` 强转时失败。
- DUCC 配置存在但没有 `cond` 时，后续表达式可能为空并执行失败，最终输出 `false`。
- MVEL 结果必须是 `Boolean`；字符串 `"true"` 不会被当作 true。
- 异常不会打断整图，当前节点会输出 `false`。

## 最小可用示例

```json
{
  "id": "has_pin_condition",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.CommonConditionProcessor",
  "option": "pin != null && pin != ''",
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "has_pin" }]
}
```
