# AbstractJsfRecallProcessor

## 一句话用途

JSF 召回类 processor 的抽象父类：解析数据源、过滤、trigger 数量和缓存等公共字段，统一调用子类提供的 `AbstractJsfInvoker`，并输出 `MaterialItems`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / JSF 召回父类 |
| 流程位置 | `process_ctx -> AbstractJsfRecallProcessor子类 -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、context 准备节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` |
| 作用边界 | 调 JSF 服务生成 `MaterialItems`，父类不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/AbstractJsfRecallProcessor.java`
- 父类：`FlowProcessor`
- Invoker 基类：`AbstractJsfInvoker`
- 输出类型：`MaterialItems`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`。
- 读 context：子类 invoker 可能读取请求字段；父类只把 `ProcessContext` 交给 invoker 构造逻辑。
- 写 context：父类不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | JSF 数据源，可动态覆盖 |
| `type` | int/string | `0` | item 构造 | 透传到 `CommonRecallConfig.type` |
| `timeout` | int/string | `0` | 公共 config | 父类解析；具体是否生效看 invoker |
| `filterByContent` | boolean | `true` | 子类/过滤 | 内容过滤配置 |
| `filterBySku` | boolean | `true` | 子类/过滤 | SKU 过滤配置 |
| `filterByAuthor` | boolean | `false` | 子类/过滤 | 作者过滤配置 |
| `filterExtFields` | map | 无 | 子类/过滤 | 额外过滤维度 |
| `recallExposureConfig` | object | 无 | 子类/过滤 | 曝光过滤扩展配置 |
| `rowConfig` | map | 无 | item 构造 | 固定补字段 |
| `poolIdKey` | string | 无 | item 构造 | poolId 来源 |
| `extraFields` | list | 无 | extData | 输出额外字段 |
| `needDupExtData` | boolean | `false` | extData | 重复字段透出 |
| `outputDefaultExtraFields` | string | `false` | extData | 默认字段透出 |
| `triggerCount` / `triggerCountParamName` | int/string | `-1` | 子类请求 | trigger/返回数量上限 |
| `multiTriggerCount` | map | 无 | 仅解析 | 父类只保存 |
| `triggerSortStrategy` | string | `index` | 子类请求 | trigger 排序策略 |
| `sortDirection` | string | 无 | 子类请求 | 排序方向 |
| `triggerType` | int/string | `0` | 子类构造 | trigger 类型 |
| `cache` / `cacheConfig` | string/object | `false` | 子类 invoker | 请求缓存 |

## 真实执行逻辑

1. `dataSetUp()` 声明输入 `ProcessContext`、输出 `MaterialItems`。
2. `doInitProcessorConfig()` 解析 JSF 和召回公共字段到 `CommonRecallConfig`。
3. `doProcess()` 读取第 0 个 `ProcessContext`。
4. 调用子类实现的 `getInvoker(processContext)`。
5. 设置 invoker 的 `bizId`。
6. `invoker.doInvoke()` 返回 `MaterialItems`。
7. emit `MaterialItems`。

## 注意事项

- 这是抽象父类，具体请求参数、返回解析和过滤逻辑都在子类 invoker 中。
- 父类解析了很多过滤字段，但不主动调用 `ExposureUtils.filter()`；是否过滤要看子类实现。
- `result == null` 时会按空输出 emit，计数为 0。
