# UserRealtimeSkuInterest

## 一句话用途

从实时用户 SKU 行为中合成一路 SKU trigger：先保留最近行为，再用累计分数补足剩余 trigger。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `process_ctx -> UserRealtimeSkuInterest -> UserInterestMerge / KKVScanProcessor` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | `UserInterestMerge`、`ConcatMultiTriggersProcessor`、`KKVScanProcessor` |
| 作用边界 | 请求用户 SKU 行为并输出一路 trigger，不写 context，不生成 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/live/UserRealtimeSkuInterest.java`
- 父类：`TriggerFetchProcessor`
- Invoker：`BehaviorUserFeatureInvoker`
- 输出类型：`MaterialItems<brTriggerItem>`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> UserRealtimeSkuInterest -> UserInterestMerge -> KKVScanProcessor
```

它输出一路融合后的 SKU trigger，不按 behavior 拆多路 emit。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems<brTriggerItem>`。
- 读 context：`pin`、`bizId`、动态 `behaviorLimit`。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | 用户特征请求 | 数据源 |
| `behaviors` | string | 空字符串 | 特征选择 | 逗号分隔；空字符串会导致请求特征列表为空或异常风险 |
| `behaviorLimit` / `behaviorLimitParamName` | map/string | 内置默认 | 请求维度 limit | 可动态覆盖每种行为 limit |
| `behaviorTriggerScore` | map<string,decimal> | 内置默认 | 行为打分 | 覆盖 click/browse/order/follow/cart 权重 |
| `triggerCount` | int/string | `-1` | 总截断 | 大于 0 时覆盖总输出上限，内置默认 60 |
| `multiTriggerCount.latest` | int | 10 | 最近行为段 | 控制 latest 段数量 |
| `multiTriggerCount.recent` | int | 30 | 最近行为段 | 控制 recent 段数量 |
| `multiPriority.latest/recent/other` | map | `priority` | trigger 字段 | 写入不同段的 `priority` |
| `priority` | int | 0 | priority 默认值 | 没有 multiPriority 时使用 |
| `matchName` | string | `""` | trigger 构造 | 写入 `triggerName` |
| `cache` | boolean/string | `false` | 用户特征请求 | 开启时走用户特征缓存 |

## 真实执行逻辑

1. 父类解析 trigger 公共字段。
2. 本类读取 behavior、limit、score、priority、matchName。
3. 选择要请求的行为特征，支持 click/browse/order/follow/cart。
4. 请求 `BehaviorUserFeatureInvoker` 获取用户行为。
5. 各行为转成 SKU trigger，并用时间衰减计算分数。
6. 先按时间倒序去重选出 `latest + recent` 个 SKU。
7. 前 `latest` 个写 latest priority，后续写 recent priority。
8. 剩余行为按 SKU 聚合累计分数。
9. 按累计分数降序补足到 `triggerCount` 或默认 60。
10. 输出一路 `MaterialItems`。

## 打分和去重

- 单条行为分数：`behaviorWeight * exp(-0.05 * hoursDiff)`，最低衰减因子为 `0.001`。
- 未来时间戳直接返回行为权重。
- 去重维度是 `triggerKey`，也就是 SKU id。

## 注意事项 / 已知疑点

- `behaviors` 默认空字符串；如果未配置，有可能构造出无效 behavior。
- `behaviorFilterConfig` 被解析但当前 `doProcess()` 未使用。
- `recentPriroty` 变量名拼写错误但不影响行为。
- priority 写入 `TriggerItem` 字段值，不是 `source` map。

## 最小可用示例

```json
{
  "id": "user_realtime_sku_interest",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.live.UserRealtimeSkuInterest",
  "option": {
    "dataSource": "dataSource/uads[user_behavior]",
    "behaviors": "click,browse,order,follow,cart",
    "triggerCount": "60",
    "matchName": "realtime_sku",
    "multiTriggerCount": {
      "latest": 10,
      "recent": 30
    },
    "multiPriority": {
      "latest": 10,
      "recent": 8,
      "other": 5
    }
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "realtime_sku_trigger" }]
}
```
