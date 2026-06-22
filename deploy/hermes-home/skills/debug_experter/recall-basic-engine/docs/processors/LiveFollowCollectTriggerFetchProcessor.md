# LiveFollowCollectTriggerFetchProcessor

## 一句话用途

调用关注收藏 JSF 服务读取用户关注的直播/作者列表，并把返回结果转成 `TriggerItem`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL`，继承自 `AbstractJsfRecallProcessor` |
| 业务阶段 | Trigger 生成 / JSF 关注列表 trigger |
| 流程位置 | `process_ctx -> LiveFollowCollectTriggerFetchProcessor -> KKVScanProcessor` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | `ConcatMultiTriggersProcessor`、`KKVScanProcessor` |
| 作用边界 | 调关注服务生成 `TriggerItem`，不生成 `BasicRecallItem`，不写 `ProcessContext` |

代码类型来自 JSF 召回父类，业务上是 trigger 生成。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/LiveFollowCollectTriggerFetchProcessor.java`
- 父类：`AbstractJsfRecallProcessor`
- Invoker：`LiveFollowCollectInvoker`
- 输出类型：`MaterialItems<brTriggerItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems<brTriggerItem>`。
- 读 context：请求 pin、bizId，父类的动态数据源和 triggerCount。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | 关注收藏 JSF 数据源 |
| `triggerCount` | int/string | `-1` | 请求构造 | pageSize；小于 0 时回退 100 |
| `triggerType` | int/string | `0` | trigger 构造 | 写入 `TriggerItem.triggerType` |
| `needTopAuthor` | boolean | `true` | 返回过滤 | true 时保留置顶作者；false 时过滤 `getTop()==true` 的结果 |

父类还会解析 `timeout`、`cache` 等字段，但当前 `LiveFollowCollectInvoker` 主路径没有直接使用父类 timeout。

## 真实执行逻辑

1. processor 解析 `needTopAuthor`。
2. `getInvoker()` 创建 `LiveFollowCollectInvoker`，写入 `processContext`、`recallConfig` 和 `needTop`。
3. invoker 构造 `PageRequest`：
   - appName 固定为 `jdos_recall-engine-forcontent`。
   - source 为 APP。
   - buid 固定 `301`。
   - siteId 固定 `cn_retail_content_follow`。
   - pin 来自请求。
   - pageNo 为 1。
   - pageSize 来自 `triggerCount`，未配或负数时为 100。
4. 调用 `FollowCollectReadApi.getFollowListByPin()`。
5. 返回列表为空会上报空结果 UMP。
6. 每个 `FollowResult` 转成 `TriggerItem`：
   - `triggerKey = bizId`。
   - `triggerName = 当前节点 id`。
   - `triggerScore = 1d`。
   - field `bizId` 也写入 item。
   - `triggerType` 来自配置。
7. emit `MaterialItems<brTriggerItem>`。

## 注意事项

- 业务上是 trigger 节点，但 `ProcessorType` 继承为 `RECALL`。
- `needTopAuthor=false` 才会过滤置顶作者；默认 true 会保留。
- 请求的业务类型固定为 `BizTypeEnum.CREATOR`。
