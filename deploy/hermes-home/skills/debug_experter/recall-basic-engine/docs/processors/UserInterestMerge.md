# UserInterestMerge

## 一句话用途

合并多路用户兴趣 trigger，按优先级和 trigger 分数排序，做全局去重、按 triggerName 的路级配额控制，并输出一路合并后的 `MaterialItems<brTriggerItem>`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `多路 Trigger -> UserInterestMerge -> KKVScanProcessor / 其他 trigger 消费节点` |
| 典型上游 | `TriggerFetchProcessor`、`CommonUADSTriggerProcessor`、`UserRealtimeSkuInterest` |
| 典型下游 | `KKVScanProcessor` 或其他读取 `MaterialItems<brTriggerItem>` 的节点 |
| 作用边界 | 只融合、排序、去重和截断 trigger，不生成 `BasicRecallItem`，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/live/UserInterestMerge.java`
- 父类：`src/main/java/com/jd/gie/content/recall/basic/api/FlowProcessor.java`
- Config：`CommonRecallConfig`
- 输出类型：`MaterialItems<brTriggerItem>`
- 外部请求：无

## 它在整张图里的位置

典型链路：

```text
TriggerFetchProcessor / CommonUADSTriggerProcessor / UserRealtimeSkuInterest
  -> UserInterestMerge
  -> KKVScanProcessor / KVScanProcessor / 其他消费 trigger 的节点
```

上游依赖是数据依赖。配置多个匿名 `depends` 时，processor 会把每一路 `MaterialItems.data()` 依次合并到同一个列表中，再统一排序、去重、截断。

## 输入 / 输出 / context

输入：

- 如果有匿名依赖，读取所有匿名依赖，类型都是 `MaterialItems`。
- 如果没有匿名依赖，读取 named index input 0，类型是 `MaterialItems`。
- 只消费 `MaterialItems.getTriggerItems()` 取出的 `brTriggerItem`。

输出：

- 只声明匿名 emit 0。
- 输出 `MaterialItems.fromTriggerItems(finalTrigger)`。
- 不读取或写入 `ProcessContext.contextData`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `triggerCount` | int/string | `-1` | 最终输出前 | `>0` 时限制合并后的总 trigger 数；`0` 和负数都不做总截断 |
| `multiTriggerCount` | map<string,int/string> | 无 | 去重扫描阶段 | key 为 `triggerName`，限制每路最多保留多少条；未配置的 triggerName 不限量 |
| `multiPriority` | map<string,int/string> | 无 | 全量排序阶段 | key 为 `triggerName`，配置命中时覆盖上游 `priority` 作为融合优先级 |
| `triggerType` | int/string | `0` | 仅解析 | 写入 `CommonRecallConfig.triggerType`，当前 `doProcess()` 未消费 |

框架字段如 `abSwitchKey`、`switchDefault`、`enable_async_timeout` 由 `FlowProcessor` 统一处理，见 [`执行框架总览`](执行框架总览.md)。

## 字段详解

### triggerCount

读取位置：`doInitProcessorConfig()`。

类型转换：`NumberUtil.parseInt(String.valueOf(...))`，所以数字和字符串数字都可以。

生效位置：`doProcess()` 末尾。先完成排序、按 triggerName 配额控制、全局去重，再做总截断。

注意：当前代码只有 `triggerCount > 0` 才截断。`triggerCount=0` 不表示输出 0 条。

### multiTriggerCount

读取位置：`doInitProcessorConfig()`。

类型转换：map 的 key 转成字符串，value 支持数字或字符串数字。

生效位置：`doProcess()` 遍历排序后的 trigger 时。

行为：

- 只对 `triggerName` 非空的 trigger 生效。
- key 必须和 `item.triggerName()` 完全一致。
- 已保留条数达到配置值后，后续同名 trigger 会被跳过。
- 只有真正加入 `finalTrigger` 的 item 才会累计计数；重复 id 被去重跳过时不累计。
- 如果某个 name 配置为 `0` 或负数，该 name 不会保留 trigger。

### multiPriority

读取位置：`doInitProcessorConfig()`。

类型转换：map 的 key 转成字符串，value 支持数字或字符串数字。

生效位置：排序 comparator 里的 `getMergePriority()`。

优先级规则：

1. 如果 `multiPriority` 包含当前 `triggerName`，使用配置值作为融合优先级。
2. 否则读取上游 `TriggerItem.getFieldValue("priority")`。
3. 如果上游也没有 `priority`，默认 `0`。

排序方向是数值越大越靠前。也就是说，`multiPriority` 是本节点的覆盖优先级；即使上游 trigger 已经写了 `priority`，只要当前 `triggerName` 命中 `multiPriority`，就以本节点配置为准。

## 真实执行逻辑

1. `dataSetUp()` 把所有匿名输入声明为 `MaterialItems`，匿名输出 0 也声明为 `MaterialItems`。
2. `doInitProcessorConfig()` 解析 `triggerCount`、`triggerType`、`multiTriggerCount`、`multiPriority`。
3. `doProcess()` 调用 `getInputData()` 收集输入。
4. 多个匿名依赖时，按 depends 下标顺序拼接所有 `MaterialItems.data()`。
5. 从拼接后的 `MaterialItems` 中取出所有 `TriggerItem`。
6. 对全部 trigger 排序：先按融合优先级降序，再按 `triggerScore` 降序。
7. 顺序扫描排序后的 trigger。
8. 如果当前 `triggerName` 的已保留数量达到 `multiTriggerCount` 配额，跳过。
9. 如果当前 `triggerKey` 已经出现过，跳过。
10. 把 trigger 加入 `finalTrigger`，并累计对应 `triggerName` 的已保留数量。
11. 如果 `triggerCount > 0`，对 `finalTrigger` 做总截断。
12. 用 `MaterialItems.fromTriggerItems(finalTrigger)` 输出到 emit 0。

## 排序、去重、截断顺序

顺序固定为：

```text
收集所有 trigger
  -> 按 multiPriority/上游 priority、triggerScore 排序
  -> 按 triggerName 配额过滤
  -> 按 triggerKey 全局去重
  -> triggerCount 总截断
  -> emit
```

全局去重维度是 `triggerKey`，排序后先遇到的 item 被保留。如果两路 trigger 命中同一个 `triggerKey`，`multiPriority` 可以决定哪一路先被保留。

## 新增功能示例配置

下面示例展示如何让 UADS trigger 写出稳定的 `triggerName`，再由 `UserInterestMerge` 按 triggerName 覆盖融合优先级。

```json
{
  "id": "uads_click_sku_trigger",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.CommonUADSTriggerProcessor",
  "option": {
    "dataSource": "featureService/UADS_USER_CLIENT",
    "timeout": 40,
    "matchName": "uads_click_sku",
    "triggerCount": "50",
    "uads_user_trigger_config": {
      "featureIdMapping": {
        "69012": "click_sku_seq"
      },
      "useNewSdk": true,
      "protoFeatureSchemaMap": {},
      "seqFeatureFlattenMap": {},
      "outputFeatureList": [
        "click_sku_seq"
      ],
      "triggerInfoMap": {
        "click_sku_seq": {
          "triggerType": "sku"
        }
      }
    }
  },
  "emits": [
    {
      "to": "uads_click_sku_trigger_items"
    }
  ]
}
```

```json
{
  "id": "user_interest_merge",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.live.UserInterestMerge",
  "option": {
    "triggerCount": "80",
    "multiTriggerCount": {
      "uads_click_sku": "30",
      "realtime_sku": 20,
      "long_interest_sku": 30
    },
    "multiPriority": {
      "uads_click_sku": 100,
      "realtime_sku": 80,
      "long_interest_sku": 50
    }
  },
  "depends": [
    {
      "to": "uads_click_sku_trigger_items"
    },
    {
      "to": "realtime_sku_trigger_items"
    },
    {
      "to": "long_interest_sku_trigger_items"
    }
  ],
  "emits": [
    {
      "to": "merged_user_interest_trigger_items"
    }
  ]
}
```

在这个配置中：

- `uads_click_sku` 最多保留 30 条，融合优先级为 100。
- `realtime_sku` 最多保留 20 条，融合优先级为 80。
- `long_interest_sku` 最多保留 30 条，融合优先级为 50。
- 如果 `realtime_sku` 上游已经写了 `priority=999`，这里仍按 `multiPriority.realtime_sku=80` 排序。
- 如果某路 triggerName 没有配置在 `multiPriority`，才会回退使用上游 `priority`。

## 最小可用示例

```json
{
  "id": "user_interest_merge",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.live.UserInterestMerge",
  "option": {},
  "depends": [
    {
      "to": "trigger_items_a"
    },
    {
      "to": "trigger_items_b"
    }
  ],
  "emits": [
    {
      "to": "merged_trigger_items"
    }
  ]
}
```

默认行为：

- 不限制总条数。
- 不限制各 `triggerName` 条数。
- 优先级只看上游 `priority`，没有则为 `0`。
- 同优先级按 `triggerScore` 降序。
- 按 `triggerKey` 去重。

## 和上游 trigger 的契约

`multiPriority` 和 `multiTriggerCount` 都依赖 `TriggerItem.triggerName()`。

常见上游写入方式：

- `CommonUADSTriggerProcessor`：配置 `matchName` 后写入 `item.triggerName()`；未配置时使用 featureName。
- `UserRealtimeSkuInterest`：使用自身 `matchName` 写入 `triggerName`。
- `UserJimdbInterest`：使用自身 `matchName` 写入 `triggerName`。
- 其他自定义 trigger 节点需要显式写 `item.triggerName()`，否则本节点无法按名称配置路级优先级和配额。

## 注意事项 / 已知疑点

- `triggerType` 被解析，但当前 `UserInterestMerge.doProcess()` 未使用它。
- 当前不支持 `triggerCountParamName` 这类动态总数覆盖。
- `triggerScore` 在排序中按 `Double` 读取；如果上游写入非 Double 类型，可能触发类型转换异常并交由 `FlowProcessor` 兜底。
- `triggerName` 为空时，不参与 `multiPriority` 和 `multiTriggerCount`，只使用上游 `priority` 和默认无限额。
- `triggerCount=0` 不会输出 0 条；只有 `triggerCount>0` 才做总截断。

## 空输入和异常

- 上游 `MaterialItems` 为空列表时，输出空 `MaterialItems`。
- 某一路匿名依赖为 null 时，该路会被跳过。
- 如果 named input 0 为空，后续访问可能抛异常，由 `FlowProcessor.process()` 统一兜底并 emit 空结果。
- 本节点不请求外部服务，不存在外部请求超时逻辑。

## 代码阅读索引

- `dataSetUp()`：声明所有匿名输入和唯一输出。
- `doInitProcessorConfig()`：读取 `triggerCount`、`multiTriggerCount`、`multiPriority`。
- `getInputData()`：收集多路输入。
- `getMergePriority()`：按 triggerName 配置覆盖上游 priority。
- `doProcess()`：排序、配额、去重、总截断和输出。
