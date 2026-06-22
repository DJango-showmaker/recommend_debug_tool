# VideoNegativeFeedbackRecallProcessor

## 一句话用途

读取用户视频负反馈记录，再扩展到视频、SKU、类目等维度，写入 `ProcessContext` 的多维过滤集合，供后续召回过滤。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 过滤数据 / 上下文准备 |
| 流程位置 | `process_ctx -> VideoNegativeFeedbackRecallProcessor -> Trigger / Recall` |
| 典型上游 | `RequestAnalysisProcessor` 或其他已经产出 `ProcessContext` 的节点 |
| 典型下游 | `KVScanProcessor`、`KKVScanProcessor`、ES/HA3 等默认读取过滤集合的召回节点 |
| 作用边界 | 查询负反馈并写多维过滤集合，不输出新的 `BasicRecallItem` |

类名里有 `Recall`，但代码类型和业务阶段都是上下文过滤准备。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/VideoNegativeFeedbackRecallProcessor.java`
- 父类：`FlowProcessor`
- 用户特征 invoker：`BehaviorUserFeatureInvoker`
- 物料特征 invoker：`ItemFeatureInvoker`
- Config：`NegativeFeedbackConfig`
- 输出类型：`ProcessContext`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> VideoNegativeFeedbackRecallProcessor -> process_ctx/context屏障 -> Trigger / Recall
```

它本身不输出 recall item，只准备过滤上下文。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是 `ProcessContext`。
- 读 context：`request.pin`、`request.bizId`。
- 写 context：
  - `contextData[paramFilterContextKey][dimension]["video_negative_feedback_" + dimension] -> Set<String>`

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `features` | string | 无 | item feature 请求 | 逗号分隔的视频特征名 |
| `dataSource` | string | 无 | 用户特征请求 | UADS/用户行为数据源 |
| `itemDataSource` | string | 无 | 视频特征请求 | item feature 数据源 |
| `timeout` | int | `40` | item feature 请求 | 物料特征超时 |
| `withinMinute` | int | `43200` | 负反馈过滤 | 负反馈有效期，默认 30 天 |
| `datasourceId` | string | 无 | 仅写入 config | 当前主流程未看到直接消费 |
| `cache` | boolean | 无 | 仅写入 config | 当前主流程未看到直接消费 |
| `negative_feedback_type` | map | 无 | 原因映射 | reason code 到字符串原因 |
| `extraFields` | list<object> | 无 | 维度映射 | reason/column/dimension 映射 |

`features` 当前只支持代码中 `USER_VIDEO_LEVEL_TWO_INDEX_MAPPING` 包含的名字：

- `video_user_id`
- `video_sku_list`
- `cid3`
- `classify_632_l4_list`

其他名字会被忽略。

## extraFields 配置含义

`extraFields` 每项会读取：

| 字段 | 作用 |
| --- | --- |
| `column` | 负反馈原因对应的特征列 |
| `dimension` | 最终写入过滤表的维度名 |
| `reason` | 负反馈原因 |

代码会构建三张 map：

- `column -> dimension`
- `reason -> dimension`
- `reason -> column`

负反馈 reason 决定使用主视频 ID，还是用 item feature 扩展到其他维度。

## 真实执行逻辑

1. 读取图级 `ProcessContext`。
2. 如果 pin 为空，直接 emit 原 context。
3. 用 `BehaviorUserFeatureInvoker` 请求 `public_user_negative_feedback`。
4. 过滤掉超出 `withinMinute` 有效期的记录。
5. 把负反馈 reason code 映射成配置中的 reason 字符串。
6. 用 `ItemFeatureInvoker` 批量查询负反馈视频的扩展特征。
7. 根据 `extraFields` 的 reason/column/dimension 映射，生成多维过滤集合。
8. 写入 `paramFilterContextKey`。
9. emit `ProcessContext`。

## 输出结构

写入示例：

```text
contextData["paramFilterContextKey"] = {
  "content": {
    "video_negative_feedback_content": ["123", "456"]
  },
  "sku": {
    "video_negative_feedback_sku": ["789"]
  }
}
```

后续 `ExposureUtils.filter()` 会按维度读取这些集合。

## 失败和空输出

- pin 为空：正常 emit 原 `ProcessContext`。
- 用户负反馈为空：正常 emit 原 `ProcessContext`。
- processor 内部捕获异常后返回 `-1`，没有显式 emit；外层 `FlowProcessor.process()` 捕获异常才会兜底。当前这里 catch 后返回 `-1`，需要注意它可能不会按异常路径自动 `emitEmpty()`。

## 注意事项 / 已知疑点

- `features` 只支持少量硬编码特征名。
- `datasourceId`、`cache` 写入 config 后，当前主流程未看到明确消费。
- 旧文档里强调的 `roadName`、`token` 等字段不在当前 processor 主路径中。

## 最小可用示例

```json
{
  "id": "video_negative_feedback",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.VideoNegativeFeedbackRecallProcessor",
  "option": {
    "dataSource": "featureService/USER_FEATURE",
    "itemDataSource": "featureService/ITEM_FEATURE",
    "features": "video_sku_list,cid3",
    "timeout": 40,
    "withinMinute": 43200,
    "negative_feedback_type": {
      "1": "dislike"
    },
    "extraFields": [
      {
        "reason": "dislike",
        "column": "0",
        "dimension": "content"
      }
    ]
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "video_negative_feedback" }]
}
```
