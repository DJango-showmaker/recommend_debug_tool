# GuaranteeContentRecallProcessor

## 一句话用途

调用内容管控 JSF 服务拉保量/兜底内容，并把返回的内容控制信息转成 `BasicRecallItem`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / JSF 内容管控召回 |
| 流程位置 | `process_ctx -> GuaranteeContentRecallProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、写入管控池参数的 context 节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`RecallResultAdapterProcessor` |
| 作用边界 | 调内容管控服务生成新的 `BasicRecallItem`，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/GuaranteeContentRecallProcessor.java`
- 父类：`AbstractJsfRecallProcessor`
- Invoker：`GuaranteeContentRecallInvoker`
- 配置：`ContentControlJsfSourceConfig`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`。
- 读 context：管控池参数、`pageNum`、`controlStrategy`、`ga_scene_id`、请求 pin/uuid/pageSize 等。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `content_control_source_config` | object | 无 | invoker 初始化/请求构造 | 内容管控 JSF source、appKey、poolName、controlType 等 |
| `dataSource` 等父类字段 | string | 无 | 父类解析 | 本类实际 invoker 使用 `content_control_source_config.source` |
| `type`、`rowConfig`、`extraFields` | 多种 | 父类默认 | 父类解析 | 当前 invoker 主路径未直接使用大部分字段 |

`content_control_source_config` 由 `ContentControlJsfSourceConfig` 接收，关键字段包括：

| 字段 | 影响 |
| --- | --- |
| `source` | JSF 数据源 |
| `poolName` | 从 context 读取控制池 id 列表的字段名 |
| `appKey` | 请求内容管控服务 |
| `controlType` / `controlScenes` / `deliveryMode` / `controlStrategy` | 请求管控策略 |
| `sceneFromParams` | true 时用 context `ga_scene_id` 覆盖 `controlScenes` |
| `dimension` | 写入输出 item 的 `brDimension` |

## 真实执行逻辑

1. processor 解析 `content_control_source_config`。
2. `getInvoker()` 创建 `GuaranteeContentRecallInvoker`。
3. invoker 从当前 `ProcessContext` 取控制池 id 列表。
4. 读取 `pageNum`，缺失时记录错误并返回空请求。
5. 组装内容管控请求：traceId、appKey、controlPoolIds、pin、uuid、pageNum、pageSize、deliveryMode、controlType、controlStrategy、controlScenes 等。
6. 调用 `ContentControlService.queryData(params)`。
7. 响应 code 不是 `"200"` 会记录错误。
8. 把每个 `ResData` 转成 `BasicRecallItem`：
   - `recallItemId` / `recallItemKey` 来自 `contentId`。
   - 默认 `matchScore = 1d`。
   - `brDimension` 来自配置。
   - `contentInfos` JSON 中的字段写入 extData，部分字段会重命名。
9. emit `MaterialItems`。

## 注意事项 / 已知疑点

- `responseParse()` 在 responseOpt 不存在时仍调用 `.get()`，理论上可能异常并交给框架兜底。
- 控制池 id 从 `poolName` 指向的 context 字段读取，并强转为 `List<String>`。
- `contentInfos` 中 `score` 会覆盖 `matchScore`，`controlPoolId` 会写入 `poolId`。
