# CommonUADSTriggerProcessor

## 一句话用途

从 UADS 拉用户特征，把指定 feature 转成 trigger 列表，输出给 `ConcatMultiTriggersProcessor` 或 `KKVScanProcessor`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `process_ctx -> CommonUADSTriggerProcessor -> ConcatMultiTriggersProcessor / KKVScanProcessor` |
| 典型上游 | `RequestAnalysisProcessor` 或其他已经产出 `ProcessContext` 的节点 |
| 典型下游 | `ConcatMultiTriggersProcessor`、`UserInterestMerge`、`KKVScanProcessor` |
| 作用边界 | 把 UADS feature 转为 `TriggerItem`，不生成召回 item，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/CommonUADSTriggerProcessor.java`
- 父类：`TriggerFetchProcessor`
- 新 SDK invoker：`CommonUADSTriggerV2Invoker`
- 老接口 invoker：`CommonUADSTriggerInvoker`
- Config：`CommonUADSTriggerConfig`
- 公共规则：[`../invokers/UADS触发Invoker.md`](../invokers/UADS触发Invoker.md)
- 输出类型：`MaterialItems<brTriggerItem>`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> CommonUADSTriggerProcessor -> ConcatMultiTriggersProcessor / KKVScanProcessor
```

适合用户画像、用户行为序列、类目/商品/作者等 UADS 特征直接作为召回 trigger 的场景。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：一个或多个 `MaterialItems`，每条 `SimpleDoc` 内部带 `brTriggerItem`。
- 读 context：`ProcessContext.request.pin`。
- 写 context：不写。
- emit 顺序：由 `uads_user_trigger_config.outputFeatureList` 和 flatten 结果决定。

## 新老分支

当前代码用：

```text
uads_user_trigger_config.featureIdMapping != null
```

判断是否走新 SDK 分支。

| 分支 | 条件 | Invoker | 推荐 |
| --- | --- | --- | --- |
| 新 SDK | `featureIdMapping != null` | `CommonUADSTriggerV2Invoker` | 新接入优先 |
| 老接口 | 不配置 `featureIdMapping` | `CommonUADSTriggerInvoker` | 兼容历史配置 |

空对象 `{}` 也是非 null，会触发新 SDK 分支，但没有 fieldId 可请求。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | UADS 数据源 |
| `timeout` | int/string | `0`，新 SDK invoker 兜底 40 | 新 SDK 请求 | `Future.get(timeout)` |
| `cache` / `cacheConfig` | string/object | `false` | invoker 请求 | 按 pin 缓存 UADS 结果 |
| `uads_user_trigger_config.featureIdMapping` | map | 无 | 分支选择/请求 | fieldId 到 featureName 映射 |
| `uads_user_trigger_config.expFlag` | string | 无 | 新 SDK request | 透传实验标识 |
| `uads_user_trigger_config.useNewSdk` | boolean | `false` | 数据源初始化 | 传给 invoker |
| `uads_user_trigger_config.outputFeatureList` | list | 无 | 输出阶段 | 决定 feature 和 emit 顺序 |
| `uads_user_trigger_config.triggerInfoMap` | map | 无 | trigger 构造 | 决定 triggerType/type |
| `uads_user_trigger_config.protoFeatureSchemaMap` | map | 无 | 复杂序列转换 | proto 字段名映射 |
| `uads_user_trigger_config.seqFeatureFlattenMap` | map | 无 | 复杂序列转换 | flatten 多路 trigger |
| `uads_user_trigger_config.*FeatureList` | object | 无 | 老接口请求 | levelOne/levelTwo 特征请求 |
| `triggerCount` | int/string | `-1` | 输出阶段 | `>0` 时限制每路 UADS trigger 输出数 |
| `matchName` | string | `""` | trigger 构造 | 非空时写入 `triggerName`，否则沿用 featureName |

继承自 JimDB trigger 的 `triggerSortStrategy` 等字段会被父类解析，但当前 `CommonUADSTriggerProcessor.doProcess()` 不使用 JimDB trigger invoker，因此排序策略仍不控制 UADS 输出。

## 新 SDK 最小配置

```json
{
  "dataSource": "featureService/UADS_USER_CLIENT",
  "timeout": 40,
  "uads_user_trigger_config": {
    "featureIdMapping": {
      "69012": "dianping_feeds_click_store_category2_id"
    },
    "useNewSdk": true,
    "protoFeatureSchemaMap": {},
    "seqFeatureFlattenMap": {},
    "outputFeatureList": [
      "dianping_feeds_click_store_category2_id"
    ],
    "triggerInfoMap": {
      "dianping_feeds_click_store_category2_id": {
        "triggerType": "cid2"
      }
    }
  }
}
```

## 真实执行逻辑

1. `dataSetUp()` 声明输入 `ProcessContext`，所有匿名 emit 都是 `MaterialItems`。
2. 父类解析通用字段，当前类解析 `uads_user_trigger_config`。
3. `doProcess()` 从 `ProcessContext.request.pin` 取 pin。
4. 如果 `featureIdMapping != null`，走新 SDK invoker；否则走老接口 invoker。
5. invoker 返回 `Map<featureName, featureValue>`。
6. processor 按 `outputFeatureList` 逐个取 feature。
7. `transToTriggerItems()` 把 feature value 转成一个或多个 `MaterialItems`。
8. 若 `triggerCount>0`，对每路 `MaterialItems` 截断。
9. 依次 emit。

UADS 请求和转换细节见 [`UADS触发Invoker`](../invokers/UADS触发Invoker.md)。

## feature value 转 trigger

普通 list：

- 每个元素 `toString()` 作为 `triggerKey`。
- 不去重、不排序；`triggerCount>0` 时输出阶段截断。

单值：

- 转成一个 trigger。

复杂 proto 序列：

- 需要 `protoFeatureSchemaMap` 和 `seqFeatureFlattenMap`。
- 每条 flatten 规则产出一路 `MaterialItems`。
- trigger id 字段固定读取 `triggerId`。

每个 trigger 固定写：

| 字段 | 来源 |
| --- | --- |
| `triggerKey` | feature 值或 flatten 行的 `triggerId` |
| `triggerName` | `matchName` 非空时取 `matchName`，否则取当前 featureName |
| `triggerType` | `triggerInfoMap[featureName].triggerType` |
| `triggerScore` | 固定 `1.0` |
| `type` | `triggerInfoMap[featureName].type` |

## outputFeatureList 和 emits

`outputFeatureList` 的顺序就是 emit 顺序。

单 feature 示例：

```json
"outputFeatureList": ["view_sku_seq"],
"emits": [{ "to": "view-sku-trigger" }]
```

多 feature 示例：

```json
"outputFeatureList": ["view_sku_seq", "cart_sku_seq"],
"emits": [
  { "to": "view-sku-trigger" },
  { "to": "cart-sku-trigger" }
]
```

如果一个 feature 配了 flatten，多路输出会连续占用多个 emit 下标，配置时要额外核对数量。

## 老接口配置要点

老分支不配 `featureIdMapping`，而是配置形如：

```json
{
  "contentRecUserFeatureList": {
    "levelOneId": 108,
    "userDataType": "content_rec_user_feature_info",
    "featureList": [
      {
        "levelTwoId": 162,
        "featureName": "user_feature_info.user_view_sku_seq_180d"
      }
    ]
  }
}
```

`featureName` 必须同时出现在：

- `featureList[].featureName`
- `outputFeatureList`
- `triggerInfoMap`

当前老分支没有读取 `userLabelList`。

## 注意事项 / 已知疑点

- 不想走新 SDK 时不要配置 `featureIdMapping`，空对象也会触发新分支。
- `outputFeatureList`、`triggerInfoMap`、`emits` 必须一起维护。
- 简单 list 特征不会自动去重、排序、截断。
- 复杂序列建议显式配置 `protoFeatureSchemaMap`、`seqFeatureFlattenMap`，普通 list 也可写空对象避免空指针风险。
- 老分支 `contentRecUserSeqFeatureList` 解析路径疑似读错 proto 字段，见 [`../utils/代码行为疑点清单.md`](../utils/代码行为疑点清单.md)。

## 节点配置示例

```json
{
  "id": "uads-click-cid2-trigger",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.CommonUADSTriggerProcessor",
  "option": {
    "dataSource": "featureService/UADS_USER_CLIENT",
    "timeout": 40,
    "uads_user_trigger_config": {
      "featureIdMapping": {
        "69012": "dianping_feeds_click_store_category2_id"
      },
      "useNewSdk": true,
      "protoFeatureSchemaMap": {},
      "seqFeatureFlattenMap": {},
      "outputFeatureList": [
        "dianping_feeds_click_store_category2_id"
      ],
      "triggerInfoMap": {
        "dianping_feeds_click_store_category2_id": {
          "triggerType": "cid2"
        }
      }
    }
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "click-cid2-trigger" }]
}
```
