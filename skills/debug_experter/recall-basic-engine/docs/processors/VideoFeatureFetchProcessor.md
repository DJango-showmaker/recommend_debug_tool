# VideoFeatureFetchProcessor

## 一句话用途

读取输入视频 trigger 的 videoId，拉取视频 UADS 特征，并按特征名分别转成新的 trigger 输出。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `Video Trigger -> VideoFeatureFetchProcessor -> KKVScanProcessor / trigger merge` |
| 典型上游 | 输出视频 `brTriggerItem` 的节点 |
| 典型下游 | `ConcatMultiTriggersProcessor`、`UserInterestMerge`、`KKVScanProcessor` |
| 作用边界 | 从视频特征派生新 trigger，不修改原 item，不生成 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/VideoFeatureFetchProcessor.java`
- 父类：`CommonUADSItemAttrProcessor`
- Invoker：`CommonUADSItemAttrV2Invoker`
- 输出类型：多个 `MaterialItems<brTriggerItem>`

## 它在整张图里的位置

典型链路：

```text
video_trigger -> VideoFeatureFetchProcessor -> video_trigger_cid3 / video_trigger_author / ...
```

它复用 item attr 配置拉视频特征，但输出是 trigger，而不是给原 item 补属性。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `MaterialItems<brTriggerItem>`。
- 输出：所有 emit 声明为 named emit，类型为 `MaterialItems<brTriggerItem>`。
- 读 context：不读业务上下文。
- 写 context：不写。
- emit 映射：输出名必须符合 `video_trigger_%s`，其中 `%s` 是 featureName。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | UADS 请求 | 数据源 |
| `uads_item_attr_config.contentItemFeature` | object | 无 | UADS 请求/输出分路 | 配置要拉取的视频特征列表 |
| `uads_item_attr_config.contentItemFeature.featureList[].featureName` | string | 无 | trigger 分组 | 决定输出名 `video_trigger_{featureName}` 和 TriggerType 查找 |

父类解析的其他 `uads_item_attr_config` 字段基本不参与本类主流程；本类强制使用 `CommonUADSItemAttrV2Invoker`，并设置 `useUADSNewSdk=true`。

## 真实执行逻辑

1. 父类解析 `uads_item_attr_config`。
2. `dataSetUp()` 声明第 0 个输入为 `MaterialItems`，所有 named emit 为 `MaterialItems`。
3. `doProcess()` 读取输入 trigger items。
4. 从每条 doc 的 `brTriggerItem.triggerKey` 解析 videoId，无法转 long 的跳过。
5. 去重得到 videoId 列表。
6. 校验 `contentItemFeature.featureList` 非空。
7. 构造 `CommonUADSItemAttrV2Invoker` 请求视频特征。
8. 遍历返回的 `videoId -> featureName -> value`。
9. 每个 featureName 用 `TriggerType.getByTriggerName(featureName)` 找 trigger type。
10. 字符串、Iterable、数组、数字都可展开为 trigger value；null、0、`"0"` 跳过。
11. 根据 named emit 名称 `video_trigger_{featureName}` 找输出下标。
12. 分特征 emit `MaterialItems.fromTriggerItems()`。

## 输出 trigger 字段

- `triggerKey`：特征值。
- `triggerType`：由 featureName 映射得到。
- `triggerScore`：固定 `1.0`。
- `jimKey`：原视频 id 字符串。

## 注意事项 / 已知疑点

- emit 必须用 named emit，并且名称要匹配 `video_trigger_{featureName}`；找不到时只记录 warn，不 emit 该特征。
- featureName 必须能映射到 `TriggerType`，否则该特征会被跳过。
- 只读取输入 doc 的 `brTriggerItem`；如果上游输出的是 `BasicRecallItem`，需要先转换。
- 输入为空或配置不完整时返回 0，但不显式 emit 空结果。

## 最小可用示例

```json
{
  "id": "video_feature_fetch",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.VideoFeatureFetchProcessor",
  "option": {
    "dataSource": "dataSource/uads[item_attr]",
    "uads_item_attr_config": {
      "contentItemFeature": {
        "itemType": "VIDEO",
        "levelOneId": 100,
        "featureList": [
          { "levelTwoId": 1, "fieldId": 101, "featureName": "cid3" },
          { "levelTwoId": 1, "fieldId": 102, "featureName": "author" }
        ]
      }
    }
  },
  "depends": [{ "to": "video_trigger" }],
  "emits": [
    { "to": "video_trigger_cid3" },
    { "to": "video_trigger_author" }
  ]
}
```
