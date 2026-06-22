# DefaultDataGeneralTriggerProcessor

## 一句话用途

`DefaultGeneralTriggerProcessor` 的数据输入版本：不直接读第 0 个 `ProcessContext` 输入，而是消费上游 `MaterialItems`，把每条 item 转成 row 后参与 JimDB trigger 查询。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL`，继承自 `DefaultJimDBRecallProcessor` |
| 业务阶段 | Trigger 生成 / 基于上游数据的 JimDB trigger |
| 流程位置 | `MaterialItems -> DefaultDataGeneralTriggerProcessor -> KKVScanProcessor` |
| 典型上游 | 已有召回 item、属性转换节点、其他能输出 `MaterialItems` 的节点 |
| 典型下游 | `ConcatMultiTriggersProcessor`、`KKVScanProcessor` |
| 作用边界 | 消费已有 item 拼 key 并生成 `TriggerItem`，不写 context，不新增 `BasicRecallItem` |

代码类型继承父类仍是 `RECALL`，但业务职责是 trigger 生成。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/DefaultDataGeneralTriggerProcessor.java`
- 父类：`DefaultGeneralTriggerProcessor`
- Invoker：`DefaultGeneralTriggerInvoker`
- 公共规则：[`DefaultGeneralTriggerProcessor`](DefaultGeneralTriggerProcessor.md)
- 输出类型：`MaterialItems<brTriggerItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖声明为 `MaterialItems`。
- 输出：第 0 个 emit 是 `MaterialItems<brTriggerItem>`。
- 读 context：图级 `ProcessContext`，用于动态数据源、过滤和 key 占位符兜底。
- 读输入 item：`processWithMaterialItems()` 会把 `SimpleDoc` 转成 `Row` 写入 invoker 参数。
- 写 context：不写。

## 当前真正生效的 option 字段

本类没有新增字段，复用父类字段：

| 字段 | 说明 |
| --- | --- |
| `keyPattern` | 可以同时使用 context 字段和输入 row 字段替换占位符 |
| `valuePattern` | JimDB value 到 trigger 的解析模板 |
| `triggerCount` / `triggerCountParamName` | trigger 总截断 |
| `triggerSortStrategy` / `sortDirection` | trigger 排序 |
| `triggerType` | 输出 trigger 类型 |
| `dataSource` / `dataSourceParamName` | JimDB 数据源 |

## 真实执行逻辑

1. `dataSetUp()` 把第 0 个输入声明为 `MaterialItems`。
2. `doProcess()` 读取输入 item；为空时 emit 空 `MaterialItems`。
3. 从图级 context 取 `ProcessContext`。
4. 把输入 `SimpleDoc` 转成 `Row` 列表，写入 `BasicRecallInvokeParam.rows`。
5. 构造 `DefaultGeneralTriggerInvoker` 查询 JimDB。
6. 输出 `MaterialItems<brTriggerItem>`。

## 注意事项

- key 占位符优先从 context/source 取，取不到时可从输入 row 中找同名字段。
- 输入为空会 emit `null` 类型的空输出，而不是带空 list 的 `MaterialItems`。
- 直接使用本类时 `ProcessorType` 仍是 `RECALL`。
