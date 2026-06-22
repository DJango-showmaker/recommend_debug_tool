# Invoker 文档索引

这一目录沉淀多个 processor 共用的外部调用和后处理规则。

在本项目里，很多 processor 只负责读 `option`、声明图输入输出、构造参数；真正的请求拼装、返回解析、过滤、去重、排序、截断，经常在 `third/*Invoker` 或 util 中完成。因此 processor 文档只保留节点自身的图接法和字段入口，公共执行细节统一引用这里。

## 当前专题

1. [`JimDB召回Invoker`](JimDB召回Invoker.md)
2. [`JimDB属性与转换Invoker`](JimDB属性与转换Invoker.md)
3. [`ES召回Invoker`](ES召回Invoker.md)
4. [`UADS触发Invoker`](UADS触发Invoker.md)
5. [`UADS属性Invoker`](UADS属性Invoker.md)
6. [`JSF召回与特征Invoker`](JSF召回与特征Invoker.md)
7. [`HA3向量召回Invoker`](HA3向量召回Invoker.md)
8. [`Vearch与Tianji向量召回Invoker`](Vearch与Tianji向量召回Invoker.md)

## 覆盖清单

本轮只覆盖 66 个 `FlowProcessor` 子类源码和父类源码中实际出现、且仓库内有源码可白盒追踪的 invoker。未被 processor 选中的 invoker 不在本目录展开；`SearcherJsfRecallProcessor` 这类外部包 invoker 只在对应 processor 文档里说明接法。

| Invoker | 文档 |
| --- | --- |
| `AbstractInvoker` | [`JimDB召回Invoker`](JimDB召回Invoker.md) |
| `CommonJimDBInvoker` | [`JimDB召回Invoker`](JimDB召回Invoker.md) |
| `TriggerFetchInvoker` | [`JimDB召回Invoker`](JimDB召回Invoker.md) |
| `DefaultGeneralTriggerInvoker` | [`JimDB召回Invoker`](JimDB召回Invoker.md) |
| `CommonKVJimDBInvoker` | [`JimDB召回Invoker`](JimDB召回Invoker.md) |
| `CommonKKVJimDBInvoker` | [`JimDB召回Invoker`](JimDB召回Invoker.md) |
| `CommonJimDBItemAttrInvoker` | [`JimDB属性与转换Invoker`](JimDB属性与转换Invoker.md) |
| `ContentExpandAttrJimDBInvoker` | [`JimDB属性与转换Invoker`](JimDB属性与转换Invoker.md) |
| `TransTriggerDimensionJimDBInvoker` | [`JimDB属性与转换Invoker`](JimDB属性与转换Invoker.md) |
| `AbstractESInvoker` | [`ES召回Invoker`](ES召回Invoker.md) |
| `LiveActivityESInvoker` | [`ES召回Invoker`](ES召回Invoker.md) |
| `CommonTriggerESInvoker` | [`ES召回Invoker`](ES召回Invoker.md) |
| `VideoBoostESInvoker` | [`ES召回Invoker`](ES召回Invoker.md) |
| `SkuCmtESInvoker` | [`ES召回Invoker`](ES召回Invoker.md) |
| `LiveSkuFilterESInvoker` | [`ES召回Invoker`](ES召回Invoker.md) |
| `CommonUADSTriggerInvoker` | [`UADS触发Invoker`](UADS触发Invoker.md) |
| `CommonUADSTriggerV2Invoker` | [`UADS触发Invoker`](UADS触发Invoker.md) |
| `CommonUADSItemAttrInvoker` | [`UADS属性Invoker`](UADS属性Invoker.md) |
| `CommonUADSItemAttrV2Invoker` | [`UADS属性Invoker`](UADS属性Invoker.md) |
| `AbstractJsfInvoker` | [`JSF召回与特征Invoker`](JSF召回与特征Invoker.md) |
| `BehaviorUserFeatureInvoker` | [`JSF召回与特征Invoker`](JSF召回与特征Invoker.md) |
| `RecallUserFeatureInvoker` | [`JSF召回与特征Invoker`](JSF召回与特征Invoker.md) |
| `ItemFeatureInvoker` | [`JSF召回与特征Invoker`](JSF召回与特征Invoker.md) |
| `GuaranteeContentRecallInvoker` | [`JSF召回与特征Invoker`](JSF召回与特征Invoker.md) |
| `LiveFollowCollectInvoker` | [`JSF召回与特征Invoker`](JSF召回与特征Invoker.md) |
| `Ha3EmbRecallInvoker` | [`HA3向量召回Invoker`](HA3向量召回Invoker.md) |
| `VearchEmbRecallInvoker` | [`Vearch与Tianji向量召回Invoker`](Vearch与Tianji向量召回Invoker.md) |
| `TianjiEmbRecallInvoker` | [`Vearch与Tianji向量召回Invoker`](Vearch与Tianji向量召回Invoker.md) |

## 外部包 invoker 边界

下面这些名字也出现在 processor 源码中，但源码不在当前仓库，无法按本文规范追到请求和返回解析实现；因此只在对应 processor 文档里说明当前节点如何组装参数和调用。

| 外部 invoker / 类型 | 出现位置 | 当前文档处理 |
| --- | --- | --- |
| `JimDbMGetInvoker.InvokerParam` | `DefaultJimDBRecallProcessor`、`KKVScanProcessor`、`ContentExpandAttrRecallProcessor` | 作为 key 占位符替换函数的参数类型；实际 JimDB 请求和解析看 [`JimDB召回Invoker`](JimDB召回Invoker.md) |
| `SearcherInvoker` | `SearcherJsfRecallProcessor` | 见 [`../processors/SearcherJsfRecallProcessor.md`](../processors/SearcherJsfRecallProcessor.md) |
| `SearcherShardInvoker` | `SearcherShardJsfRecallProcessor` | 见 [`../processors/SearcherShardJsfRecallProcessor.md`](../processors/SearcherShardJsfRecallProcessor.md) |
| `SearcherAsyncShardInvoker` | `SearcherShardJsfRecallProcessor` | 见 [`../processors/SearcherShardJsfRecallProcessor.md`](../processors/SearcherShardJsfRecallProcessor.md) |
| `SearcherShardInvokerV3` | `SearcherShardJsfRecallProcessor` | 见 [`../processors/SearcherShardJsfRecallProcessor.md`](../processors/SearcherShardJsfRecallProcessor.md) |

## 阅读建议

- 看 `TriggerFetchProcessor`、`KVScanProcessor`、`KKVScanProcessor` 前，先读 [`JimDB召回Invoker`](JimDB召回Invoker.md)。
- 看 `CommonESRecallProcessor`、`TopicCommonEsRecallProcessor`、`VideoBoostESRecallProcessor` 前，先读 [`ES召回Invoker`](ES召回Invoker.md)。
- 看 `CommonUADSTriggerProcessor` 前，先读 [`UADS触发Invoker`](UADS触发Invoker.md)。
- 看 `CommonUADSItemAttrProcessor`、`MultiSourceItemAttrProcessor` 前，先读 [`UADS属性Invoker`](UADS属性Invoker.md) 或 [`JimDB属性与转换Invoker`](JimDB属性与转换Invoker.md)。
- 看 `AbstractJsfRecallProcessor` 子类前，先读 [`JSF召回与特征Invoker`](JSF召回与特征Invoker.md)。
- 看 `Ha3EmbRecallProcessor` 前，先读 [`HA3向量召回Invoker`](HA3向量召回Invoker.md)。
- 看 `VearchEmbRecallProcessor`、`TianjiEmbRecallProcessor` 前，先读 [`Vearch与Tianji向量召回Invoker`](Vearch与Tianji向量召回Invoker.md)。
