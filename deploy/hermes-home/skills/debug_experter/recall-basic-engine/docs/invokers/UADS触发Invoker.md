# UADS 触发 Invoker

## 一句话用途

解释 `CommonUADSTriggerProcessor` 如何从 UADS 读取用户特征，并把特征值转换成一个或多个 `TriggerItem` 输出。

## 代码定位

- Processor：`CommonUADSTriggerProcessor`
- 老接口 invoker：`CommonUADSTriggerInvoker`
- 新 SDK invoker：`CommonUADSTriggerV2Invoker`
- Config：`CommonUADSTriggerConfig`
- 输出对象：`TriggerItem`

UADS item 属性富化分支不在本文，见 [`UADS属性Invoker`](UADS属性Invoker.md)。

## 分支选择

当前 processor 用下面条件决定新老分支：

```text
uads_user_trigger_config.featureIdMapping != null
```

- 非 null：走 `CommonUADSTriggerV2Invoker`
- null：走 `CommonUADSTriggerInvoker`

空对象 `{}` 也是非 null，会触发新 SDK 分支，但请求字段为空，通常不是想要的配置。

## 新 SDK 分支

### 请求构造

`CommonUADSTriggerV2Invoker.requestParse()` 使用：

- `pin`：来自 `ProcessContext.request.pin`
- `fieldIdList`：`featureIdMapping.keySet()`
- `expFlag`：透传到 UADS request
- `forceBot`：来自 `RpcContext.isForceBot()`

`dataSource` 会用于初始化 `UadsClient`。

### 返回映射

返回后，按 `featureIdMapping` 做转换：

```text
fieldId -> featureName -> featureValue
```

例如：

```json
{
  "69012": "dianping_feeds_click_store_category2_id"
}
```

UADS 返回 fieldId `69012` 的值，会写到本地 key `dianping_feeds_click_store_category2_id`。

### timeout

新 SDK 分支会使用 `recallConfig.timeout`：

```text
userClient.getOnlineData(request).get(timeout, TimeUnit.MILLISECONDS)
```

未配置时默认 40ms。

## 老接口分支

老分支按 `levelOneId + levelTwoId` 请求特征。

当前显式读取的配置块：

- `userFeatureList`
- `userBehaviorList`
- `contentRecUserFeatureList`
- `contentRecUserSeqFeatureList`
- `hldsUserBehaviorFeatureList`
- `nonPolarUserFeatureList`

`userLabelList` 在配置模型中存在，但当前 `requestParse()` 没有构造请求。

老分支返回后会把不同 levelOne 分组拍平成：

```text
featureName -> featureValue
```

如果不同分组里出现相同 featureName，会抛重复 key 异常。

## feature value 转 trigger

`CommonUADSTriggerProcessor.transToTriggerItems()` 负责把 UADS 返回值转成输出。

### 普通 list

如果值是 list，且没有命中复杂 schema：

1. 每个元素 `toString()`
2. 变成一个 `TriggerItem.triggerKey`
3. 整个 list 输出成一个 `MaterialItems`

这里不做去重、排序；processor 输出阶段会在 `triggerCount>0` 时截断。

### 单值

如果值不是 list，直接 `toString()` 后转成一个 trigger。

### proto 序列 flatten

如果 `protoFeatureSchemaMap` 包含当前 featureName，会把 proto message 先转成 map，再按 `seqFeatureFlattenMap[featureName].flattenList` 分多路输出。

每条 flatten 规则会：

- 根据 `field`、`operation`、`value` 过滤序列行。
- 从行里的 `triggerId` 字段取 triggerKey。
- 用 `fieldMaxNum` 限制该路最多条数，默认 10000。

当 `field=ts` 时，`value` 被解释为“距当前时间的时间差”，实际比较值为：

```text
System.currentTimeMillis() - value
```

### json schema 序列

代码里有静态 `jsonFeatureSchemaMap`，但仓库内未看到注册入口。当前可稳定说明的是 proto schema 路径。

## 输出和 emit 顺序

`outputFeatureList` 决定读取哪些 feature，也决定 emit 顺序。

普通 feature 一项对应一个 emit 下标。

复杂 flatten feature 可能一个 feature 输出多路 `MaterialItems`，processor 会连续占用多个 emit 下标。因此配置 flatten 时，`emits` 数量要按实际输出路数配置。

每个 `TriggerItem` 固定写：

| 字段 | 来源 |
| --- | --- |
| `triggerKey` | feature 值，或 flatten 后的 `triggerId` |
| `triggerName` | `matchName` 非空时取 `matchName`，否则取 featureName |
| `triggerType` | `triggerInfoMap[featureName].triggerType` |
| `triggerScore` | 固定 `1.0` |
| `type` | `triggerInfoMap[featureName].type` |

## 注意事项

- 新 SDK 分支由 `featureIdMapping != null` 触发，空对象也会触发。
- `outputFeatureList`、`triggerInfoMap`、`emits` 必须一起维护。
- 普通 list 不去重、不排序、不截断。
- `protoFeatureSchemaMap` 和 `seqFeatureFlattenMap` 对复杂序列要配套出现。
- `contentRecUserSeqFeatureList` 老分支解析方法当前读取的是 `userInfo.getContentRecUserFeatureInfo()`，不是 `getContentRecUserSequence2FeatureInfo()`；这是高风险疑点。
