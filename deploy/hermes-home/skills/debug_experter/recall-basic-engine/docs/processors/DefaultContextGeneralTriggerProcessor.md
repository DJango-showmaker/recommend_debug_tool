# DefaultContextGeneralTriggerProcessor

## 一句话用途

`DefaultGeneralTriggerProcessor` 的空实现子类，沿用“从 `ProcessContext` 拼 JimDB key 并输出 trigger”的默认路径。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL`，继承自 `DefaultJimDBRecallProcessor` |
| 业务阶段 | Trigger 生成 / JimDB context trigger |
| 流程位置 | `process_ctx -> DefaultContextGeneralTriggerProcessor -> KKVScanProcessor` |
| 典型上游 | `RequestAnalysisProcessor`、context 准备节点 |
| 典型下游 | `ConcatMultiTriggersProcessor`、`KKVScanProcessor` |
| 作用边界 | 读取 context 拼 key，生成 `TriggerItem`，不写 context，不生成 recall item |

代码类型和业务阶段不完全一致：直接继承链返回 `RECALL`，但业务职责是 trigger 生成。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/DefaultContextGeneralTriggerProcessor.java`
- 父类：`DefaultGeneralTriggerProcessor`
- Invoker：`DefaultGeneralTriggerInvoker`
- 公共规则：[`DefaultGeneralTriggerProcessor`](DefaultGeneralTriggerProcessor.md)
- 输出类型：`MaterialItems<brTriggerItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems<brTriggerItem>`。
- 读 context：`keyPattern` 占位符、动态数据源、动态 triggerCount。
- 写 context：不写。

## 当前真正生效的 option 字段

本类没有新增字段，完全复用 `DefaultGeneralTriggerProcessor`：

- JimDB 公共字段：`dataSource`、`keyPattern`、`valuePattern`、`type`、`timeout`、`batchSize`、`shardNum` 等。
- trigger 字段：`triggerCount`、`triggerCountParamName`、`triggerSortStrategy`、`sortDirection`、`triggerType`。

## 真实执行逻辑

这个类没有重写任何方法，运行时行为等同于：

```text
ProcessContext
  -> DefaultGeneralTriggerProcessor.doProcess()
  -> DefaultGeneralTriggerInvoker
  -> MaterialItems<brTriggerItem>
```

适合 key 完全由请求上下文决定的 JimDB trigger 召回。

## 注意事项

- 本类只是命名语义更清楚的空子类；字段和坑点都看父类文档。
- 如果希望图平台按 `ProcessorType.TRIGGER` 分类，优先确认是否能使用 `TriggerFetchProcessor`。
