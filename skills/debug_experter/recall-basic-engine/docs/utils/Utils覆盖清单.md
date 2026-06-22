# Utils 覆盖清单

## 一句话用途

记录 66 个 processor 及其 processor 父类源码中实际出现的 `Utils` / `Util` 类，并指向对应专题文档；对同名外部工具和仅在被选中 invoker 中出现的本地工具单独标边界。

## 口径

本清单按 processor 源码和 processor 父类源码统计，不把所有 invoker 内部 helper 都展开为 utils 专题。invoker 内部才出现的工具，如 `DateUtils`、`TriggerPerKeyDetailUtils`、`TrivialLogUtil`，在对应 invoker 文档中按行为说明。

`ConvertUtil`、`StrUtils` 有同名类需要注意：processor 源码直接 import 的分别是外部 `com.jd.ninen.util.ConvertUtil`、`com.jd.gie.core.model.util.StrUtils`；本目录下的同名工具没有在 processor 源码中直接出现，而是在被 processor 选中的 invoker 中影响请求 / 返回转换或 JimDB value 解析，因此放在单独补充表和参数转换专题里说明。

另外，processor 源码里也会出现 Hutool、Guava、框架侧和 UADS SDK 的基础工具类。这类工具不是本项目 `operator/utils` 下的公共机制文档对象，除非它们直接决定某个 processor 的业务行为，否则不单独建 utils 专题。

当前宽扫到的外部基础工具包括：

- `CharSequenceUtil`、`CollUtil`、`CollectionUtil`、`CollectionUtils`
- `ContextUtils`、`ProcessContextUtil`、`SpringUtils`、`ThreadUtils`
- `FieldNameEnumUtils`、`JsonUtils`、`MapUtil`、`MapUtils`
- `NumberUtil`、`NumberUtils`、`ObjectUtil`、`StrUtil`、`StrUtils`、`StringUtils`
- `MD5Util`、`RoundRobinUtil`、`SchemaUtil`

## 19 个 processor 源码直连工具类

| 工具类 | 主要用途 | 文档 |
| --- | --- | --- |
| `BizCounterLogUtils` | RECALL outputCount、merge 后 matchName 计数异步日志 | [`框架日志与监控Utils`](框架日志与监控Utils.md) |
| `LogUtil` | 统一补 nodeId / graphId / requestId 的日志入口，同时写 trace log | [`框架日志与监控Utils`](框架日志与监控Utils.md) |
| `MonitorUtils` | cache 命中率、JimDB 返回数、通用 count 监控 | [`框架日志与监控Utils`](框架日志与监控Utils.md) |
| `PVLogInfoUtils` | PV 维度异步日志，trigger 输出可选记录 | [`框架日志与监控Utils`](框架日志与监控Utils.md) |
| `RecallMonitorUtils` | 环境前缀 UMP key 和 processor 级监控 key | [`框架日志与监控Utils`](框架日志与监控Utils.md) |
| `RequestUtils` | 从 `ProcessContext` / `ContextUtils` 读取请求参数、超时和 request context | [`框架日志与监控Utils`](框架日志与监控Utils.md)、[`参数解析与模板Utils`](参数解析与模板Utils.md) |
| `TraceUtils` | trace debug 开关和节点 trace 数据写入 | [`框架日志与监控Utils`](框架日志与监控Utils.md) |
| `DataUtils` | `FormatTransProcessor` 的路径取值和随机采样 | [`参数解析与模板Utils`](参数解析与模板Utils.md) |
| `ObjectMapperUtils` | Jackson mapper 和对象序列化 | [`参数解析与模板Utils`](参数解析与模板Utils.md) |
| `RecallParamUtils` | `matchCount`、`triggerCount`、`triggerCountPerKey` 等动态覆盖 | [`参数解析与模板Utils`](参数解析与模板Utils.md) |
| `StringFormatUtils` | JimDB key/value 占位符模板替换 | [`参数解析与模板Utils`](参数解析与模板Utils.md) |
| `JimUtils` | `valuePattern` 解析成 `JimDBValuePatternFormat` | [`JimDB解析与召回后处理Utils`](JimDB解析与召回后处理Utils.md) |
| `JimInvokeResultParseUtils` | JimDB/ES 输出 extraFields、默认 extData、rowConfig 补充 | [`JimDB解析与召回后处理Utils`](JimDB解析与召回后处理Utils.md) |
| `ScorerUtils` | MVEL 分数重写、按 itemId 聚合 valueScore 排序 | [`JimDB解析与召回后处理Utils`](JimDB解析与召回后处理Utils.md) |
| `TriggerUtils` | 从 context 字符串或 `SimpleDoc` 列表解析 trigger | [`JimDB解析与召回后处理Utils`](JimDB解析与召回后处理Utils.md) |
| `ExposureUtils` | 内容、作者、SKU、ext 过滤执行 | [`过滤模型说明`](过滤模型说明.md) |
| `LocalDocUtils` | 从 `SimpleDoc` / 嵌套 `MatchDocs` 按路径取字段 | [`输出转写Utils`](输出转写Utils.md) |
| `RecallUtils` | clone 外部 `RecallItem` / `RecallItemInner` / `Item` | [`输出转写Utils`](输出转写Utils.md) |
| `RowUtils` | adapter 输出阶段读取 Row 字段和 deliverMode 常量 | [`输出转写Utils`](输出转写Utils.md) |

## 被选中 invoker 使用的本地工具类

| 工具类 | 出现位置 | 文档 |
| --- | --- | --- |
| `ConvertUtil` | `GuaranteeContentRecallInvoker`，由 `GuaranteeContentRecallProcessor` 选中 | [`参数解析与模板Utils`](参数解析与模板Utils.md) |
| `StrUtils` | `CommonJimDBInvoker`，由 JimDB trigger / KV / KKV processor 选中 | [`参数解析与模板Utils`](参数解析与模板Utils.md) |

## 阅读建议

- 想看框架兜底、trace、日志、监控：读 [`框架日志与监控Utils`](框架日志与监控Utils.md)。
- 想看动态参数、模板、类型转换：读 [`参数解析与模板Utils`](参数解析与模板Utils.md)。
- 想看 JimDB value 和 recall item 后处理：读 [`JimDB解析与召回后处理Utils`](JimDB解析与召回后处理Utils.md)。
- 想看最终输出和格式转换：读 [`输出转写Utils`](输出转写Utils.md)。

## 外部工具边界

这些外部工具对 processor 行为有直接影响，但源码不在本仓库或不属于本项目 utils 目录，当前只在对应 processor 文档或专题中说明其影响点。

| 外部工具 | 出现位置 | 行为影响 |
| --- | --- | --- |
| `MD5Util` | `RequestAnalysisProcessor` | 用于生成 `MD5_PIN` / `md5Pin`，见 [`../processors/RequestAnalysisProcessor.md`](../processors/RequestAnalysisProcessor.md) |
| `RoundRobinUtil` | `SearcherShardJsfRecallProcessor` | 决定分片选择，见 [`../processors/SearcherShardJsfRecallProcessor.md`](../processors/SearcherShardJsfRecallProcessor.md) |
| `SchemaUtil` | `UserVideoBehaviorsFetchProcessor` | 构造视频行为序列 schema，见 [`../processors/UserVideoBehaviorsFetchProcessor.md`](../processors/UserVideoBehaviorsFetchProcessor.md) |
| 外部 `ConvertUtil` | `SearcherJsfRecallProcessor` | `com.jd.ninen.util.ConvertUtil`，用于 Searcher 请求参数转换，见 [`../processors/SearcherJsfRecallProcessor.md`](../processors/SearcherJsfRecallProcessor.md) |
| 外部 `StrUtils` | `DefaultJimDBRecallProcessor`、`KKVScanProcessor`、`ContentExpandAttrRecallProcessor` 等 | `com.jd.gie.core.model.util.StrUtils`，用于 key 占位符提取、字符串 trim / empty 判断 |
