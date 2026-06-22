# UserVideoBehaviorsFetchProcessor

## 一句话用途

从视频用户行为序列特征中抽取 videoId，按配置去重、过滤和截断后输出一路视频 trigger。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | Trigger 生成 / 融合 |
| 流程位置 | `process_ctx -> UserVideoBehaviorsFetchProcessor -> KKVScanProcessor / trigger merge` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | `ConcatMultiTriggersProcessor`、`UserInterestMerge`、`KKVScanProcessor` |
| 作用边界 | 请求用户视频行为特征并输出 video trigger，不写 context，不生成 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/UserVideoBehaviorsFetchProcessor.java`
- 父类：`TriggerFetchProcessor`
- Invoker：`BehaviorUserFeatureInvoker`
- 输出类型：`MaterialItems<brTriggerItem>`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> UserVideoBehaviorsFetchProcessor -> KKVScanProcessor
```

它只输出一路 trigger，emit 名不由代码写死，但日志中使用 `user_video_behavior_trigger`。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems<brTriggerItem>`。
- 读 context：`pin`、`bizId`、动态 `behaviorLimit`、动态 `behaviorCount`、动态播放时长阈值。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | 用户特征请求 | 数据源 |
| `behaviorLimit` | map<string,int> | 无 | 特征选择/截断 | key 是 UADS fieldName，value 是单特征数量上限 |
| `behaviorLimitParamName` | string | 无 | 请求前 | 从 context 动态覆盖 `behaviorLimit` |
| `behaviorCount` | string/int | 无 | 输出前 | 总 trigger 上限 |
| `behaviorCountParamName` | string | 无 | 输出前 | 从 context 动态覆盖总上限 |
| `playTimeLimitParamName` | string | 无 | click 序列过滤 | 从 context 取播放时长阈值 |
| `behaviorSeq` | list<string> | 无 | 特征处理顺序 | 指定不同视频行为特征的处理顺序 |
| `behaviorTriggerScore` | map<string,decimal> | 空 map | trigger 构造 | key 为特征名，value 写入 triggerScore |
| `cache` | boolean/string | `false` | 用户特征请求 | 开启时走用户特征缓存 |

## 真实执行逻辑

1. 父类解析 trigger 公共字段。
2. 本类读取 behavior limit、count、playTimeLimit、behaviorSeq、triggerScore。
3. 从 context 动态读取 `behaviorCount` 和 `behaviorLimit`。
4. `behaviorLimit` 的 keySet 决定要请求哪些 `FieldNameEnum`。
5. 请求 `BehaviorUserFeatureInvoker` 获取用户视频行为特征。
6. 如果配置了 `behaviorSeq`，按它重排特征处理顺序。
7. 每个特征值按预置 schema 解成 `MapDataTable`。
8. `user_click_video_seq` 使用包含 `videoPlayTime` 的 schema，并可按播放时长过滤。
9. 提取去重后的 `videoId`，每个特征最多保留 `behaviorLimit` 条。
10. 不同特征之间再次按 `triggerKey` 去重。
11. 按 `behaviorCount` 总截断。
12. 输出 `MaterialItems.fromTriggerItems()`。

## 注意事项 / 已知疑点

- 要请求的特征完全来自 `behaviorLimit` 的 keySet；如果没有静态或动态 limit map，就不会请求任何特征。
- `behaviorTriggerScore` 缺少某个 featureName 时，该 trigger 的 score 会是 null。
- `playTimeLimitParamName` 只对 `user_click_video_seq` 生效。
- `doProcess()` 捕获异常后返回 `-1`，不是显式 emit 空 `MaterialItems`。

## 最小可用示例

```json
{
  "id": "user_video_behaviors_fetch",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.UserVideoBehaviorsFetchProcessor",
  "option": {
    "dataSource": "dataSource/uads[user_behavior]",
    "behaviorLimit": {
      "user_click_video_seq": 50,
      "user_browse_video_seq": 50
    },
    "behaviorCount": "80",
    "behaviorSeq": ["user_click_video_seq", "user_browse_video_seq"],
    "behaviorTriggerScore": {
      "user_click_video_seq": 1.0,
      "user_browse_video_seq": 0.8
    }
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "user_video_behavior_trigger" }]
}
```
