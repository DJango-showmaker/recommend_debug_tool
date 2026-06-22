# UserBehaviorsFetchProcessor

## 一句话用途

从用户行为特征中提取 SKU/QUERY 等行为，按行为类型分别输出多路 trigger。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `process_ctx -> UserBehaviorsFetchProcessor -> trigger merge / KKVScanProcessor` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | `ConcatMultiTriggersProcessor`、`UserInterestMerge`、`KKVScanProcessor` |
| 作用边界 | 请求用户行为特征并生成 trigger，不写 context，不生成 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/UserBehaviorsFetchProcessor.java`
- 父类：`TriggerFetchProcessor`
- Invoker：`BehaviorUserFeatureInvoker`
- 输出类型：多个 `MaterialItems<brTriggerItem>`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> UserBehaviorsFetchProcessor -> UserInterestMerge / KKVScanProcessor
```

每个 behavior 对应一个 emit 下标。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：所有匿名 emit 都是 `MaterialItems<brTriggerItem>`。
- 读 context：`pin`、`bizId`、动态数据源、动态 `behaviorLimit`。
- 写 context：不写。
- emit 顺序：按 `behaviors` 配置顺序输出。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | 用户特征请求 | 数据源 |
| `behaviors` | string | 必填 | 特征选择/emit 分路 | 逗号分隔，如 `click,browse,order,query,follow,cart` |
| `behaviorLimit` | map<string,int> | 无 | 请求/输出 | 每种行为的维度 limit |
| `behaviorLimitParamName` | string | 无 | 请求前 | 从 context 动态覆盖 `behaviorLimit` |
| `behaviorTriggerScore` | map<string,decimal> | 无 | trigger 构造 | 每种行为写入的 triggerScore |
| `behaviorFilterConfig` | object | 无 | click 行为过滤 | 支持 `site` 和 `ts` 两类过滤 |
| `triggerType` | int/string | `0` | trigger 构造 | 父类解析，写入 `TriggerItem.triggerType` |
| `cache` | boolean/string | `false` | 用户特征请求 | 开启时走用户特征缓存 |

## 支持的行为

当前映射来自 `USER_SKU_BEHAVIOR_LEVEL_TWO_INDEX_MAPPING`：

| behavior | 用户特征 |
| --- | --- |
| `click` | `UserBehaviorInfo.user_click_sku` |
| `browse` | `UserBehaviorInfo.user_browse_sku` |
| `order` | `UserBehaviorInfo.user_order_sku` |
| `query` | `UserBehaviorInfo.user_query_key` |
| `follow` | `UserBehaviorInfo.user_follow_sku` |
| `cart` | `UserBehaviorInfo.user_add_cart_sku` |

## 真实执行逻辑

1. 父类解析 trigger 公共字段。
2. 本类读取 `behaviors`、`behaviorLimit`、`behaviorLimitParamName`、`behaviorTriggerScore`、`behaviorFilterConfig`。
3. 根据 behavior 列表构造 `FieldNameEnum` 列表。
4. 从 `ProcessContext` 动态读取 behavior limit。
5. 构造 `BehaviorUserFeatureInvoker`，设置 pin、bizId、features、dimensionLimitMap。
6. 请求用户特征；`cache=true` 时走缓存。
7. 根据 `triggerSortStrategy` 选择解析逻辑；当前 `rank` 和 `random` 都回落到 index 解析。
8. 每个 behavior 单独解析成 `List<TriggerItem>`。
9. 按 `behaviorLimit` 截断。
10. 按 behavior 顺序分别 emit。

## behaviorFilterConfig

当前只在 click 行为中使用：

- `field=site`：过滤 `UserClickSku.site`。
- `field=ts`：用 `当前时间 - detail.ts` 作为左值过滤点击明细。

过滤表达式使用 `FilterOperationConfig.operation.eval(left, value)`。

## 注意事项 / 已知疑点

- `behaviors` 必填，缺失会在 `split()` 时异常。
- 如果没有配置 `behaviorTriggerScore`，当前代码后续调用 `getBehaviorTriggerScore().getOrDefault()` 可能空指针。
- `triggerSortStrategy=rank/random` 当前没有独立排序逻辑，实际与 index 一样。
- emit 数量应与 behavior 数量匹配，否则多余 behavior 的 emit 可能失败。

## 最小可用示例

```json
{
  "id": "user_behaviors_fetch",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.UserBehaviorsFetchProcessor",
  "option": {
    "dataSource": "dataSource/uads[user_behavior]",
    "behaviors": "click,browse,order",
    "triggerType": "1",
    "behaviorLimit": {
      "click": 50,
      "browse": 50,
      "order": 20
    },
    "behaviorTriggerScore": {
      "click": 1.0,
      "browse": 1.0,
      "order": 2.0
    }
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [
    { "to": "user_sku_behavior_click_trigger" },
    { "to": "user_sku_behavior_browse_trigger" },
    { "to": "user_sku_behavior_order_trigger" }
  ]
}
```
