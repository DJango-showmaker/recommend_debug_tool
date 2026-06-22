# SequenceTriggerFetchProcessor

## 一句话用途

从用户特征服务读取序列特征，按 `seqTriggerWeights` 配置把多个序列字段转成不同类型的 trigger 输出。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `process_ctx -> SequenceTriggerFetchProcessor -> KKVScanProcessor / trigger merge` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | `ConcatMultiTriggersProcessor`、`UserInterestMerge`、`KKVScanProcessor` |
| 作用边界 | 读取用户序列特征并生成 trigger，不生成 recall item，不写 context |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/SequenceTriggerFetchProcessor.java`
- 父类：`TriggerFetchProcessor`
- Invoker：`RecallUserFeatureInvoker`
- 输出类型：多个 `MaterialItems<brTriggerItem>`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> SequenceTriggerFetchProcessor -> ConcatMultiTriggersProcessor -> KKVScanProcessor
```

它虽然继承 `TriggerFetchProcessor`，但当前 `doProcess()` 不走 JimDB trigger invoker，而是请求用户特征。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：每个匿名 emit 都是一路 `MaterialItems<brTriggerItem>`。
- 读 context：`pin`、`bizId`、动态数据源等。
- 写 context：不写。
- emit 下标：按 `seqTypes` 拆分后的顺序，与匿名 emit 下标一一对应。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | 用户特征请求 | 数据源 |
| `seqTriggerWeights` | map | 无 | 特征选择/打分 | `seqType -> weight -> featureNameList` |
| `seqTypes` | string | 无 | emit 分路 | 逗号分隔，决定输出路数和顺序 |
| `triggerSortStrategy` | string | `index` | trigger 生成 | `index` / `rank` / `random` |
| `triggerCount` | int/string | `-1` | 截断 | 默认每个 seqType 总上限 |
| `multiTriggerCount` | map<string,int> | 无 | 截断 | 按 triggerType 名称，如 `sku`、`cid3` 覆盖上限 |
| `cache` | boolean/string | `false` | 用户特征请求 | 开启时走 `CommonMethods.addFeaturesWithCache()` |

## 真实执行逻辑

1. 父类解析 trigger 公共字段。
2. 本类读取 `seqTriggerWeights` 和 `seqTypes`。
3. 从 `seqTriggerWeights` 收集所有要请求的 `FieldNameEnum`。
4. 请求 `RecallUserFeatureInvoker` 获取用户特征；如果 `cache=true`，走用户特征缓存。
5. 每个 emit 下标读取对应 `seqType`。
6. 取 `seqTriggerWeights[seqType]` 得到字段组。
7. 按 `triggerSortStrategy` 选择 index/rank/random 逻辑。
8. 只处理 `FieldNameEnum.FieldType.LIST` 类型字段。
9. 每个 list 值转成一个 `TriggerItem`。
10. trigger score 来自该字段对应的 weight。
11. trigger type 由 seqType 映射：`cid3/shop/brand/sku`。
12. 按 `triggerCount` 或 `multiTriggerCount[triggerTypeName]` 截断后 emit。

## 注意事项 / 已知疑点

- `seqTypes` 必须和匿名 emits 数量匹配；代码直接用 `seqTypeList.get(i)`。
- 仅支持 `cid3`、`shop`、`brand`、`sku` 四种 seqType 到 TriggerType 的映射。
- `seqTriggerWeights` 为空或缺某个 seqType 时，后续代码可能空指针。
- `rank` 是按字段 weight 排序，不是按每个 trigger value 自身分数排序。

## 最小可用示例

```json
{
  "id": "sequence_trigger_fetch",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.SequenceTriggerFetchProcessor",
  "option": {
    "dataSource": "dataSource/uads[user_feature]",
    "seqTypes": "sku,cid3",
    "seqTriggerWeights": {
      "sku": {
        "1.0": ["UserBehaviorInfo.user_browse_sku"]
      },
      "cid3": {
        "0.8": ["ContentRecVideoFeatureInfoProto.cid3"]
      }
    },
    "triggerSortStrategy": "index",
    "multiTriggerCount": {
      "sku": 50,
      "cid3": 20
    }
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [
    { "to": "user_behavior_sku_sequence_trigger" },
    { "to": "user_behavior_cid3_sequence_trigger" }
  ]
}
```
