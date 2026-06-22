# AbstractSimpleDataProcessor

## 一句话用途

为使用 AnyFlow 注解式 `@Depend` / `@Emit` 字段的简单 processor 提供一个空的 `dataSetUp()` 基类。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | 抽象类本身没有 `getProcessorType()` |
| 业务阶段 | 抽象基类 / 接图辅助 |
| 流程位置 | 被具体 processor 继承 |
| 典型上游 | 不直接接图 |
| 典型下游 | `AdaptorResultDimTransProcessor` 等子类 |
| 作用边界 | 只覆盖 `dataSetUp()` 返回 true，不声明输入输出，不实现处理逻辑 |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/common/AbstractSimpleDataProcessor.java`
- 父类：`FlowProcessor`
- 子类示例：`AdaptorResultDimTransProcessor`

## 当前真正生效的 option 字段

抽象类本身不读取业务 option。

## 真实执行逻辑

1. 继承 `FlowProcessor`。
2. 覆盖 `dataSetUp()`，固定返回 `true`。
3. 不声明任何 dependency / emit。
4. 不实现 `doProcess()` 或 `getProcessorType()`，由子类负责。

## 注意事项

- 这是抽象基类，不应该作为图里的 `opClassName` 直接使用。
- 子类如果依赖注解式输入输出，需要确认运行时框架是否会基于注解注入 `InputData` / `OutputData`。
