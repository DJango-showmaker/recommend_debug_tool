# JSF 召回与特征 Invoker

## 一句话用途

解释 processor 通过 JSF / 统一数据服务 / 内容管控 / 关注服务读取数据时，invoker 层如何构造请求、设置超时、解析返回并输出 `MaterialItems`。

## 覆盖范围

| Invoker | 入口 processor | 输出 |
| --- | --- | --- |
| `AbstractJsfInvoker` | `AbstractJsfRecallProcessor` 及子类 | JSF 数据源、超时和通用调用底座 |
| `GuaranteeContentRecallInvoker` | `GuaranteeContentRecallProcessor` | `MaterialItems<brBasicRecallItem>` |
| `LiveFollowCollectInvoker` | `LiveFollowCollectTriggerFetchProcessor` | `MaterialItems<brTriggerItem>` |
| `RecallUserFeatureInvoker` | `SequenceTriggerFetchProcessor` 等用户行为类节点的父 invoker | 用户特征 Map |
| `BehaviorUserFeatureInvoker` | `UserBehaviorsFetchProcessor`、`UserVideoBehaviorsFetchProcessor`、`VideoNegativeFeedbackRecallProcessor` 等 | 用户行为特征请求 |
| `ItemFeatureInvoker` | `VideoNegativeFeedbackRecallProcessor` | 商品/内容特征请求 |

`RecallItemFeatureInvoker` 是 `ItemFeatureInvoker` 的父类，processor 源码未直接引用，但 `ItemFeatureInvoker` 的并发请求和超时来自它。

## JSF 底座

`AbstractJsfInvoker.doInvoke()` 有两种数据源来源：

- 构造时传入 `JsfConfig`：直接用这个 config 创建 JSF client。
- 构造时传入 `dataSource` 字符串：从全局配置按 key 读取 `JsfConfig`。

如果 `jsfConfig.timeout > 0`，会把这个值写入 `RpcContext` 的 `HIDDEN_KEY_REQUEST_TIMEOUT`，调用结束后再移除。找不到数据源时返回空。

`AbstractJsfRecallProcessor` 会统一解析：

- `dataSource` / `dataSourceParamName`
- `timeout`
- `type`
- 过滤字段和 `recallExposureConfig`
- `rowConfig`、`extraFields`、`outputDefaultExtraFields`
- trigger 截断和排序字段
- `cache` / `cacheConfig`

但这些字段是否生效，取决于具体 invoker 有没有消费。

## GuaranteeContentRecallInvoker

### 请求构造

入口配置块是 `content_control_source_config`，被解析成 `ContentControlJsfSourceConfig`。

请求会从 `ProcessContext` 取：

- `poolName` 指向的 controlPoolIds，取不到或为空时返回 null。
- `pageNum`，缺失时记录错误并返回 null。
- `controlStrategy`，请求里存在时覆盖配置值。
- `recallGASceneId`，且 `sceneFromParams=true` 时用第一个值覆盖 `controlScene`。

固定透传字段包括 traceId、appKey、pin、uuid、pageNum、pageSize、deliveryMode、controlType、controlStrategy、controlScene 等。

### 调用和解析

`invoke()` 调用 `ContentControlService.queryData(params)`。返回为空或 code 不是成功值时只打日志和监控，不抛业务异常。

返回 `ResData` 会转成 `BasicRecallItem`：

- `recallItemId` / `recallItemKey` 取 `contentId`。
- 初始 `matchScore=1.0`。
- `brDimension` 写成配置里的 `dimension`。
- `dataMap.contentInfos` 会按 JSON 解析。
- `score` 会覆盖 `matchScore`。
- `controlPoolId` 会同时写 `poolId`。
- `xt`、`currentPv`、`targetPv`、`level` 等字段会映射成 `weight`、`reachPV`、`goalPV`、`level` 等本地 ext 字段。

这个 invoker 不执行曝光过滤，输出后是否过滤要看后续节点。

## LiveFollowCollectInvoker

请求固定调用关注服务：

- appName：`jdos_recall-engine-forcontent`
- buid：`301`
- siteId：`cn_retail_content_follow`
- pin：请求 pin
- pageNo：1
- pageSize：`triggerCount`，未配或小于 0 时默认 100
- bizType：`CREATOR`

`needTopAuthor` 在 processor 中解析后写到 invoker 的 `needTop`：

- `needTop=true`：保留置顶作者。
- `needTop=false`：过滤 `FollowResult.getTop()==true` 的记录。

输出 `TriggerItem`：

| 字段 | 来源 |
| --- | --- |
| `triggerKey` | `FollowResult.bizId` |
| `triggerName` | 当前 nodeId |
| `triggerScore` | 固定 `1.0` |
| `triggerType` | `CommonRecallConfig.triggerType` |
| ext `bizId` | `FollowResult.bizId` |

## 用户特征 invoker

`RecallUserFeatureInvoker` 继承框架侧 `UserFeatureInvoker`，负责调用统一用户数据服务并把返回 proto 拍成：

```text
pin -> Map<FieldNameEnum, Object>
```

它会检查：

- response code 是否成功。
- 是否有 `pinData`。
- `pinData` 中是否有 `deviceInfo`。

解析时按 FieldNameEnum 的 class 选择二级 proto：

- `UserBehaviorFeature` -> `getUserBehaviorInfo()`
- `UserLabelFeature` -> `getUserLabelInfo()`
- `UserFeature` -> `parseFromUserFeatureInfo()`
- `ContentRecUserFeature` / `BizUserFeatures` -> `parseFromContentRecUserFeatureInfo()`
- `ContentRecUser2Feature` -> `parseFromContentRecUserSequence2FeatureInfo()`
- `HuangLiuDaShouUserBehaviorFeature` -> `getHldsUserBehaviorFeatureInfo()`
- `NonpolarUserFeature` -> `getNonpolarUserFeatureInfo()`

`BehaviorUserFeatureInvoker` 只覆盖 request 构造。它按 levelOne 分组 feature，并支持 `dimensionLimitMap`：

- 未配置限制：直接请求该 fieldId。
- 配置为 0：跳过该 feature。
- 配置为正数：写入 `FieldOption.maxNum`。

## 商品特征 invoker

`ItemFeatureInvoker` 构造 `ItemServiceRequest`：

- 设置 token，或 fallback 到 clientId / posId。
- 设置 `itemType`。
- itemIds 用 int64。
- features 按 levelOne 分组，levelTwo 写 fieldId。

父类 `RecallItemFeatureInvoker` 并发调用 `ItemDataService.getData()`：

- 线程池：`ItemFeatureExecutor`，默认 64-128。
- 单批 future 使用 `timeout`，默认 40ms。
- 总等待也使用同一个 `timeout`。
- 超时或异常记录日志后返回已成功的响应列表。

## 注意事项

- `AbstractJsfRecallProcessor` 解析的过滤字段并不保证在所有 JSF invoker 生效；保障召回和关注召回当前没有走 `ExposureUtils.filter()`。
- `GuaranteeContentRecallInvoker.responseParse()` 对空 response 只打印日志，随后直接 `responseOpt.map(ApiResult::getData).get()`，空返回路径有潜在异常风险，最终通常由框架兜底为空。
- `LiveFollowCollectInvoker` 的 `needTop` 字段名和 processor 的 `needTopAuthor` 配置方向容易读反：`needTop=false` 才过滤置顶作者。
- 用户特征和商品特征 invoker 输出的是特征结构，不是通用 JimDB/ES 的 `BasicRecallItem`。
