# ActivityCoinLayerProcessor

## 一句话用途

通过 JSF 查询活动币/红包层内容，必要时从 JimDB 兜底随机取一个内容，最终输出一条特殊召回 item。

它是业务定制召回节点，不是通用 KV/KKV/JimDB recall。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / 业务定制 JSF 召回 |
| 流程位置 | `process_ctx -> ActivityCoinLayerProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor` 或其他已经产出 `ProcessContext` 的节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`GenericMergeProcessor` |
| 作用边界 | 最多生成一条活动币/红包层 `BasicRecallItem`，失败时输出空，不走通用曝光过滤 |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/ActivityCoinLayerProcessor.java`
- 父类：`FlowProcessor`
- 外部服务：`ActivityCoinLayerService`
- 兜底存储：JimDB `Cluster.get()`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> ActivityCoinLayerProcessor -> Merge
```

它通常直接把自己的结果送入 merge。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `MaterialItems`。
- 读 context：`poolName` 指向的 poolId、`pin`、`uuid`、`client`、`clientVersion`。
- 写 context：不写。
- 过滤：不走统一 `ExposureUtils.filter()`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `poolName` | string | `joy_video_pool_id` | 请求前 | 从 context 取 poolId |
| `jsfDataSource` | string | 无 | JSF 初始化 | 活动币服务数据源 |
| `jimId` | string | 无 | 视频兜底 | 视频兜底 JimDB 数据源 |
| `redisKey` | string | `recall_default_v6_953_video_0` | 视频兜底 | 视频兜底 key |
| `liveJimId` | string | 无 | 直播兜底 | 直播兜底 JimDB 数据源 |
| `liveRedisKey` | string | `living_liveroom_list_186_0` | 直播兜底 | 直播兜底 key |
| `matchName` | string | 无 | item 构造 | 写入 `BasicRecallItem.matchName` |
| `matchPriority` | int | 无 | item 构造 | 写入 merge 优先级 |
| `rowConfig` | map | 无 | item 构造 | 补进 `extData` |

当前实现没有读取旧文档中可能提到的 `dimension`。

## 真实执行逻辑

1. 从 `ProcessContext` 读取 `poolName` 对应 poolId。
2. 根据 poolId 判断类型：
   - 包含 `lucky_money_pool`：视频。
   - 包含 `lucky_money_live`：直播。
3. 校验 `pin`、`uuid`、`client`、`clientVersion`。
4. 初始化 `ActivityCoinLayerService`。
5. 调用 `queryCoinTagByClientInfo()`。
6. 如果 JSF 返回 dto 且有 `imgUrl`，用 dto 构造 item。
7. 如果 dto 缺内容 ID，按类型从 JimDB 随机兜底。
8. 输出单条 `BasicRecallItem`；失败则输出空 `MaterialItems`。

## 输出字段

通用字段：

- `matchScore=1.0`
- `type=2`
- `matchName` 来自配置
- `matchPriority` 来自配置
- `extData.luckyId`
- `extData.imgUrl`
- `extData.title`
- `extData.stage`
- `extData.type`
- `extData.transparentInfo`
- `rowConfig` 中所有字段

视频内容会补：

- `recallItemId`
- `vid`
- `authorId`
- `cid3`
- `skuId`
- `tag`
- `pool_id=lucky_money_pool`
- `contentType=300`

直播内容会补：

- `recallItemId`
- `vid`
- `pool_id=lucky_money_live`
- `contentType=200`

## 兜底格式

视频 JimDB value 期望格式：

```text
contentId:extra,authorId,cid3,skuId,tag;contentId:extra,authorId,cid3,skuId,tag
```

直播 JimDB value 期望格式：

```text
liveId1,liveId2,liveId3
```

都会随机取一条。

## 注意事项 / 已知疑点

- 不走统一曝光/负反馈过滤路径。
- 样例图里如果把过滤准备节点挂在它前面，多数只是统一排图习惯。
- 输出的 `pool_id` 是固定常量，不是请求原始 poolId。
- `dimension` 当前不生效。

## 最小可用示例

```json
{
  "id": "bottomguide_video_luckymoney_recall",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.ActivityCoinLayerProcessor",
  "option": {
    "poolName": "joy_video_pool_id",
    "jsfDataSource": "dataSource/jsf[ActivityCoinLayerService]",
    "jimId": "dataSource/jimDb[cluster23452]",
    "redisKey": "recall_default_v6_953_video_0",
    "liveJimId": "dataSource/jimDb[cluster23653]",
    "liveRedisKey": "living_liveroom_list_186_0",
    "matchName": "bottomguide_video_luckymoney_recall",
    "matchPriority": 1,
    "rowConfig": { "deliverMode": 2 }
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "bottomguide_video_luckymoney_recall_item" }]
}
```
