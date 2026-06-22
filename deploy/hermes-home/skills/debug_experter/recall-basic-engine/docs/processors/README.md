# Processor 白盒化文档

这一目录是当前项目 processor 使用文档的主入口。

目标是按当前代码真实行为解释每个节点怎么接图、读哪些配置、把配置传到哪里、最终怎样影响请求、过滤、排序、截断和输出。写作规范见 [`../撰写规范.md`](../撰写规范.md)。

## 阅读顺序

1. [`执行框架总览`](执行框架总览.md)
2. [`图配置约定`](图配置约定.md)
3. [`召回阶段总览`](召回阶段总览.md)
4. [`按阶段索引`](按阶段索引.md)
5. [`../utils/README.md`](../utils/README.md)
6. [`../invokers/README.md`](../invokers/README.md)
7. 按链路阅读具体 processor

## 典型链路

一条常见召回图可以按下面顺序读：

1. [`RequestAnalysisProcessor`](RequestAnalysisProcessor.md)
2. [`CommonExposureJimDBFetchProcessor`](CommonExposureJimDBFetchProcessor.md)
3. [`VideoNegativeFeedbackRecallProcessor`](VideoNegativeFeedbackRecallProcessor.md)
4. [`TriggerFetchProcessor`](TriggerFetchProcessor.md)
5. [`CommonUADSTriggerProcessor`](CommonUADSTriggerProcessor.md)
6. [`UserInterestMerge`](UserInterestMerge.md)
7. [`ConcatMultiTriggersProcessor`](ConcatMultiTriggersProcessor.md)
8. [`KKVScanProcessor`](KKVScanProcessor.md)
9. [`KVScanProcessor`](KVScanProcessor.md)
10. [`Ha3EmbRecallProcessor`](Ha3EmbRecallProcessor.md)
11. [`ActivityCoinLayerProcessor`](ActivityCoinLayerProcessor.md)
12. [`BasicRecallCommonPriorityMergeProcessor`](BasicRecallCommonPriorityMergeProcessor.md)
13. [`RecallResultAdapterProcessor`](RecallResultAdapterProcessor.md)

## 当前文档状态

当前同名覆盖：`66/66` 个 `FlowProcessor` 子类。历史/待核实的 `ContextZsetJimDBFetchProcessor` 已移至 [`../archive/processors/ContextZsetJimDBFetchProcessor`](../archive/processors/ContextZsetJimDBFetchProcessor.md)，当前未找到同名 Java 类。

覆盖口径：

- 单篇 processor 文档覆盖当前召回图中可作为节点使用的 `FlowProcessor` 直接或间接子类。
- `FlowProcessor` 本身是抽象基类，公共行为写在 [`执行框架总览`](执行框架总览.md)，不作为同名节点文档计数。
- `IMergeProcessor` 是接口，`DagDebugProcessorLoader` 是调试加载器，`TriggerParseContextProcessor` 当前只是空壳类，都不是可直接配置的召回节点。
- `AppDebugProcessor`、`BizParamProcessOp` 属于旧式 DataSet/预处理链路，不走本目录文档约定的 `ProcessorType`、`depends`、`emits` 和 `FlowProcessor` 兜底机制；如果后续进入召回图 `opClassName`，需要按新口径另补文档。

| 文档 | 状态 |
| --- | --- |
| `召回阶段总览` | 新增的介绍性文档，按上下文 / trigger / recall / 其他给出高层分类 |
| `RequestAnalysisProcessor` | 当前代码白盒文档 |
| `CommonExposureJimDBFetchProcessor` | 当前代码白盒文档 |
| `ContentExposureJimDBFetchProcessor` | 当前代码白盒文档，旧式内容/作者曝光 context key |
| `BlacklistFetchProcessor` | 当前代码白盒文档，多维黑名单过滤集合 |
| `BotbarParamParseProcessor` | 当前代码白盒文档，解析 chaseKeyWord 和 sku_id |
| `DPBizProcessProcessor` | 当前代码白盒文档，点评 geohash / 地域 / tab pool 前置处理 |
| `UserEmbFetchProcessor` | 当前代码白盒文档，模型预测用户向量写入 context |
| `CommonConditionProcessor` | 当前代码白盒文档，MVEL 条件布尔输出 |
| `ParseExpoFromContextProcessor` | 当前代码白盒文档，包含过滤表结构疑点 |
| `MainPageLiveSkuFilterProcessor` | 当前代码白盒文档，包含 named/anonymous 依赖疑点 |
| `LiveRecallFilterProcessor` | 当前代码白盒文档，代码类型为 recall 但业务为 live sku 有效性过滤辅助 |
| `CommonFilterProcessor` | 当前代码白盒文档，MaterialItems 通用字段过滤 |
| `VideoNegativeFeedbackRecallProcessor` | 当前代码白盒文档 |
| `DefaultJimDBRecallProcessor` | 当前代码白盒文档，JimDB 召回公共父类 |
| `DefaultGeneralTriggerProcessor` | 当前代码白盒文档，JimDB trigger 公共父类 |
| `DefaultContextGeneralTriggerProcessor` | 当前代码白盒文档，context 输入的 JimDB trigger 空子类 |
| `DefaultDataGeneralTriggerProcessor` | 当前代码白盒文档，MaterialItems 输入的 JimDB trigger 子类 |
| `TriggerFetchProcessor` | 当前代码白盒文档，JimDB 细节引用 invoker 专题 |
| `CommonUADSTriggerProcessor` | 当前代码白盒文档，UADS 细节引用 invoker 专题 |
| `LiveFollowCollectTriggerFetchProcessor` | 当前代码白盒文档，代码类型为 recall 但业务为关注列表 trigger |
| `ContextTriggerExtractProcessor` | 当前代码白盒文档，从 context 抽取 trigger |
| `SequenceTriggerFetchProcessor` | 当前代码白盒文档，用户序列特征转 trigger |
| `UserBehaviorsFetchProcessor` | 当前代码白盒文档，用户 SKU/QUERY 行为转多路 trigger |
| `UserVideoBehaviorsFetchProcessor` | 当前代码白盒文档，视频行为特征转 trigger |
| `UserRealtimeSkuInterest` | 当前代码白盒文档，实时 SKU 行为融合 trigger |
| `UserJimdbInterest` | 当前代码白盒文档，JimDB 长期兴趣 trigger |
| `UserInterestMerge` | 当前代码白盒文档，包含 triggerName 路级优先级和配额控制 |
| `ConcatMultiTriggersProcessor` | 当前代码白盒文档 |
| `CommonUADSItemAttrProcessor` | 当前代码白盒文档，代码类型为 trigger 但业务为属性富化 |
| `MultiSourceItemAttrProcessor` | 当前代码白盒文档，UADS/JimDB 多来源属性富化 |
| `VideoFeatureFetchProcessor` | 当前代码白盒文档，视频特征派生 trigger |
| `BasicRecallItem2TriggerItemProcessor` | 当前代码白盒文档，recall item 转 trigger 桥接 |
| `ConcatMultiRecallItemsProcessor` | 当前代码白盒文档，多路 recall items 拼接 |
| `CommonRenameProcessor` | 当前代码白盒文档，包含依赖声明疑点 |
| `WithDependencyProcessor` | 当前代码白盒文档，MaterialItems 顺序屏障 |
| `WithContextDependencyProcessor` | 当前代码白盒文档，透传第 0 个 context 输入 |
| `ContextWithDependencyProcessor` | 当前代码白盒文档，输出图级 context |
| `IdentityContextProcessor` | 当前代码白盒文档，context 透传 |
| `AbstractSimpleDataProcessor` | 当前代码白盒文档，SimpleDoc 转换类公共父类 |
| `SimpleDocConverterProcessor` | 当前代码白盒文档，内置 item 展开为 SimpleDoc |
| `AdaptorResultDimTransProcessor` | 当前代码白盒文档，最终 `RecallItem` 维度展开 |
| `TransformItemAttrProcessor` | 当前代码白盒文档，MVEL 转写 item 字段 |
| `FormatTransProcessor` | 当前代码白盒文档，MaterialItems 转 context 结果 |
| `KKVScanProcessor` | 当前代码白盒文档，KKV 细节引用 invoker 专题 |
| `KVScanProcessor` | 当前代码白盒文档，KV 细节引用 invoker 专题 |
| `Cid3ToSkuTransProcessor` | 当前代码白盒文档，trigger 维度转换 JimDB 派生节点 |
| `ContentExpandAttrRecallProcessor` | 当前代码白盒文档，基于已有 item 的 JimDB 扩展召回 |
| `CommonESRecallProcessor` | 当前代码白盒文档，ES 召回公共父类 |
| `ESItemAttrProcessor` | 当前代码白盒文档，代码类型为 ES recall 但业务为召回后属性富化 |
| `VideoBoostESRecallProcessor` | 当前代码白盒文档，视频 boost ES 召回 |
| `VideoCommonEsRecallProcessor` | 当前代码白盒文档，视频通用 ES 召回 |
| `TopicCommonEsRecallProcessor` | 当前代码白盒文档，Topic trigger ES 召回，包含缓存监控疑点 |
| `SkuCmtESRecallProcessor` | 当前代码白盒文档，SKU 评论 ES 召回 |
| `AbstractEmbRecallProcessor` | 当前代码白盒文档，向量召回公共父类 |
| `Ha3EmbRecallProcessor` | 当前代码白盒文档，HA3 细节引用 invoker 专题 |
| `VearchEmbRecallProcessor` | 当前代码白盒文档，Vearch 向量召回 |
| `TianjiEmbRecallProcessor` | 当前代码白盒文档，Tianji 多段向量 SQL 召回 |
| `AbstractJsfRecallProcessor` | 当前代码白盒文档，JSF 召回公共父类 |
| `SearcherJsfRecallProcessor` | 当前代码白盒文档，Searcher JSF 召回 |
| `SearcherShardJsfRecallProcessor` | 当前代码白盒文档，Searcher 分片 JSF 召回 |
| `GuaranteeContentRecallProcessor` | 当前代码白盒文档，内容管控保量召回 |
| `ActivityCoinLayerProcessor` | 当前代码白盒文档 |
| `BasicRecallCommonPriorityMergeProcessor` | 当前代码白盒文档 |
| `GenericMergeProcessor` | 当前代码白盒文档，通用 merge 策略入口 |
| `MainPageLiveSkuMergeProcessor` | 当前代码白盒文档，首页直播 SKU 专用 merge |
| `RecallResultAdapterProcessor` | 当前代码白盒文档 |
| [`ContextZsetJimDBFetchProcessor`](../archive/processors/ContextZsetJimDBFetchProcessor.md) | 历史/待核实文档；当前未找到同名 Java 类，已从当前 processor 主目录隔离 |

## 文档约定

- 以代码路径为准；字段名、旧文档、注释和直觉冲突时，优先写代码行为。
- 每篇 processor 文档开头先给出 `ProcessorType`、业务阶段、流程位置、典型上下游和作用边界。
- 字段说明要写到生效点；只被解析但未看到消费点的字段放入疑点。
- Processor 和 Invoker 拆开写；多个 processor 共用的请求/解析/截断逻辑放到 `docs/invokers`。
- 特别显眼说明默认过滤、排序、截断和空输出行为。
