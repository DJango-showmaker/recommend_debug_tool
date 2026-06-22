# UADS 属性 Invoker

## 一句话用途

解释 `CommonUADSItemAttrProcessor` / `MultiSourceItemAttrProcessor` 如何按内容、SKU、作者三类 id 批量拉属性，并把属性写回已有 `BasicRecallItem.extData`。

## 覆盖范围

| Invoker | 入口 processor | 数据源 |
| --- | --- | --- |
| `CommonUADSItemAttrInvoker` | `CommonUADSItemAttrProcessor` | 统一 ItemDataService 老接口 |
| `CommonUADSItemAttrV2Invoker` | `CommonUADSItemAttrProcessor`、`MultiSourceItemAttrProcessor` | UADS 新 SDK |

`MultiSourceItemAttrProcessor` 在 `itemAttrSourceType=UADS` 时也复用这组 invoker；`itemAttrSourceType=JIMDB` 时见 [`JimDB属性与转换Invoker`](JimDB属性与转换Invoker.md)。

## processor 分支

顶层配置块是 `uads_item_attr_config`，解析成 `CommonUADSItemAttrConfig`。

| 字段 | 行为 |
| --- | --- |
| `useUADSClient` | `true` 走 `CommonUADSItemAttrV2Invoker`，否则走 `CommonUADSItemAttrInvoker` |
| `useNewCache` | 只在 V2 分支生效，控制是否使用新 cache 流程 |
| `contentItemFeature` | 用 `recallItemId` 作为查询 id |
| `skuFeatureList` | 用 `subItemId` 作为查询 id |
| `authorFeatureList` | 用 `authorId` 作为查询 id |
| `queryBatchSize` | V2 SDK 请求 batch size，默认 50 |
| `enableServerCache` | V2 SDK 请求里的 server cache 开关 |

processor 会把输入 `MaterialItems<brBasicRecallItem>` 原样 emit，属性补充是对其中 item 的原地修改。

## 并发和超时

processor 会为内容、SKU、作者配置分别提交任务：

```text
MaterialItems
  -> 按 id 分组 BasicRecallItem
  -> 每组 invoker.doInvoke()
  -> result[id] 写回同 id 的所有 item.extData
```

任务线程池优先取 Spring bean `itemAttrTaskExecutor`，取不到用默认 `ThreadUtils.ioExecutorService(8, 160, ...)`。

等待阶段使用 `CommonRecallConfig.timeout` 作为总超时；超时会 cancel 当前 future，并记录日志。已经写回的属性不会回滚。

## 老接口分支

`CommonUADSItemAttrInvoker` 调统一 ItemDataService。

### 请求构造

`requestParse()` 先按 `batchSize` 拆 id；`batchSize <= 0` 时默认 300。

每个 batch 构造 `ItemServiceRequest`：

- token 非空时写 token，否则写 clientId / posId。
- `itemType` 来自 `ItemFeatureListConfig.itemType`。
- levelOne 来自 `ItemFeatureListConfig.levelOneId`。
- levelTwo 来自每个 `SingleFeatureConfig.levelTwoId`。
- itemId 全部作为 int64。
- `ErrorPolicy=IGNORE`。

### 返回解析

`parseLevelTwoFeature()` 按 itemType 和 levelOne 选择二级 proto：

| itemType / levelOne | 解析来源 |
| --- | --- |
| `SKU` + 1 | `skuBaseInfo` |
| `SKU` + 2 | `skuMiningInfo` |
| `SKU` + 106 | `contentRecSkuFeatureInfo` |
| `SKU` + 108 | `HuangLiuDaShouSkuFeatureInfo.parseFrom(...)` |
| `SKU` + 130 | `MarketChannelSkuFeatureInfo.parseFrom(...)` |
| `NAVI_WIDGET` | `contentRecWidgetFeatureInfo` |
| `LIVE` | `contentRecLiveFeatureInfo` |
| `CREATOR` | `contentRecCreatorFeatureInfo` |
| `TALENT` | `contentRecTalentFeatureInfo` |
| `VIDEO` | `contentRecVideoFeatureInfo` |
| `ANCHOR` | `contentRecAnchorFeatureInfo` |
| `PROMOTION` | `promotionBaseInfo` |
| `SPU_INFO` | `spuPromotionBaseInfo` |
| `BRAND` | `brandBaseInfo` |

每个 feature 用 `levelTwoId` 找 proto field，最终写成：

```text
itemId -> featureName -> value
```

如果字段是 List 且 `fieldMaxNum > 0`，只保留前 N 个；否则保留原值。

### cache

如果 `ItemFeatureListConfig.cacheConfig` 非空，会按 id 使用 `CommonCacheFactory` 的本地 cache。cache 命中统计通过 `MonitorUtils.reportCacheHit()` 上报。

## 新 SDK 分支

`CommonUADSItemAttrV2Invoker` 覆盖实际请求：

```text
UadsRequest
  keyList = itemIds 去重后的字符串
  fieldIdList = featureList.fieldId 去重
  expFlag = itemFeatureListConfig.expFlag
  queryBatchSize = uads_item_attr_config.queryBatchSize 或 50
  enableServerCache = uads_item_attr_config.enableServerCache
  forceBot = RpcContext.isForceBot()
```

请求通过 `UadsClient.getOnlineData(request).get(timeout, TimeUnit.MILLISECONDS)` 完成。timeout 取 `CommonRecallConfig.timeout`，未配置时默认 40ms。

返回解析按 `key + fieldId` 读取：

- 有值：写到 `featureName`。
- status 不是 `REQUEST_OK`：记录 warn。
- 没有值：该 feature 不写入 map。

`useNewCache=true` 时，V2 会把全部 id 合并后先查 cache，只对未命中 id 重新分批请求；否则复用父类的 batch 并发逻辑。

## 注意事项

- 属性节点不新增 item，只修改输入 item 的 `extData`。
- 内容、SKU、作者的 id 来源不同，字段缺失会导致对应任务不发请求。
- V2 的 `SingleFeatureConfig` 要有 `fieldId`；老接口分支主要用 `levelTwoId`。
- 作者 V2 分支当前过滤条件写的是 `x -> x.recallItemId() != null`，但 idExtractor 用 `authorId`；配置作者属性时要确认上游 `authorId` 一定非空。
- 同一个 id 对应多条 item 时，返回属性会写回所有同 id 的 item。
