# DefaultGeneralTriggerProcessor

## 一句话用途

在 `DefaultJimDBRecallProcessor` 的基础上增加 trigger 字段解析，把 JimDB value 转成 `TriggerItem` 输出，是 JimDB trigger 类节点的公共父类。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL`，继承自 `DefaultJimDBRecallProcessor` |
| 业务阶段 | Trigger 生成 / JimDB trigger 父类 |
| 流程位置 | `process_ctx / MaterialItems -> DefaultGeneralTriggerProcessor/子类 -> KKVScanProcessor` |
| 典型上游 | `RequestAnalysisProcessor`，或可转成 row 的 `MaterialItems` |
| 典型下游 | `ConcatMultiTriggersProcessor`、`UserInterestMerge`、`KKVScanProcessor` |
| 作用边界 | 生成 `TriggerItem`，不生成 `BasicRecallItem`，不写 `ProcessContext` |

代码类型继承父类仍是 `RECALL`，但业务上是 trigger 生成父类。具体 `TriggerFetchProcessor` 会覆盖为 `ProcessorType.TRIGGER`。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/DefaultGeneralTriggerProcessor.java`
- 父类：`DefaultJimDBRecallProcessor`
- Invoker：`DefaultGeneralTriggerInvoker`
- 公共规则：[`../invokers/JimDB召回Invoker.md`](../invokers/JimDB召回Invoker.md)
- 输出类型：`MaterialItems<brTriggerItem>`

## 输入 / 输出 / context

- 默认输入：第 0 个匿名依赖是 `ProcessContext`。
- 可复用路径：`processWithMaterialItems()` 会把输入 item 转成 row，供 `DefaultDataGeneralTriggerProcessor` 使用。
- 输出：第 0 个 emit 是 `MaterialItems`。
- 读 context：数据源、key 模板、triggerCount 动态覆盖等。
- 写 context：不写。

## 当前真正生效的 option 字段

除 `DefaultJimDBRecallProcessor` 的 JimDB 公共字段外，本类额外解析：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `triggerCount` / `triggerCountParamName` | int/string | `-1` | trigger 截断 | 输出 trigger 总数上限 |
| `multiTriggerCount` | map | 无 | 仅解析 | 当前本类主路径未看到稳定消费点 |
| `triggerSortStrategy` | string | `index` | trigger 截断前 | `rank` / `index` 等策略 |
| `sortDirection` | string | 无 | trigger 排序 | `asc` / `desc` |
| `triggerType` | int/string | `0` | trigger 构造 | 写入 `TriggerItem.triggerType` |
| `valuePattern` | string | 无 | trigger 解析 | 由 `JimUtils.parseValuePattern()` 解析成 trigger 格式 |

## 真实执行逻辑

1. 父类解析 JimDB 公共配置。
2. 本类解析 trigger 数量、排序、类型等字段。
3. `afterInitProcessorConfig()` 用 `JimUtils.parseValuePattern()` 解析 value pattern。
4. `doProcess()` 默认读取 `ProcessContext`。
5. `buildInvokerParam()` 写入 `triggerCount`、`triggerSortStrategy`、`triggerType`、`valuePatternFormat`。
6. 构造 `DefaultGeneralTriggerInvoker`。
7. invoker 查询 JimDB 并把 value 转成 `TriggerItem`。
8. 输出 `MaterialItems<brTriggerItem>`。

## 和 TriggerFetchProcessor 的关系

`TriggerFetchProcessor` 是更常用的业务节点；它继承本类并把类型调整为 `TRIGGER`，同时使用更专门的 `TriggerFetchInvoker`。

本类本身可以直接配图，但文档读者一般应优先查看具体子类。

## 注意事项 / 已知疑点

- 业务上是 trigger 节点，但 `getProcessorType()` 没在本类覆盖，因此直接使用时类型仍是父类的 `RECALL`。
- `initValuePattern()` 被覆盖为 `null`，本类依赖 `valuePatternFormat`，不是父类的通用 parser。
- `multiTriggerCount` 被解析进 config，但当前本类主流程未看到稳定消费点。
