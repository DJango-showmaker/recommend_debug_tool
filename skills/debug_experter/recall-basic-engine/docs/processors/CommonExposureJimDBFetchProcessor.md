# CommonExposureJimDBFetchProcessor

## 一句话用途

从 JimDB 拉曝光或过滤集合，按维度写入 `ProcessContext`，供后续 KV/KKV/ES 召回过滤使用。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 过滤数据 / 上下文准备 |
| 流程位置 | `process_ctx -> CommonExposureJimDBFetchProcessor -> Trigger / Recall` |
| 典型上游 | `RequestAnalysisProcessor` 或其他已经产出 `ProcessContext` 的节点 |
| 典型下游 | `KVScanProcessor`、`KKVScanProcessor`、ES/HA3 等会读取过滤集合的召回节点 |
| 作用边界 | 从 JimDB 拉过滤集合并写入 `ProcessContext`，不生成 trigger 或 recall item |

代码上继承 `DefaultGeneralTriggerProcessor`，但当前节点的 `getProcessorType()` 返回 `CONTEXT`，业务上是过滤上下文准备节点。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/CommonExposureJimDBFetchProcessor.java`
- 父类：`DefaultGeneralTriggerProcessor`
- Invoker：`CommonJimDBInvoker`
- 公共 JimDB 规则：[`../invokers/JimDB召回Invoker.md`](../invokers/JimDB召回Invoker.md)
- 输出类型：`ProcessContext`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> CommonExposureJimDBFetchProcessor -> process_ctx/context屏障 -> Trigger / Recall
```

这个节点的输出 payload 仍是 `ProcessContext`。下游依赖它，通常是为了保证过滤集合已经写入 context，而不是为了读取 emit 对象。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是同一个 `ProcessContext`。
- 读 context：拼 JimDB key、动态数据源等。
- 写 context：
  - `contextData[expo_ctx_key] -> Set<String>`
  - `contextData[paramFilterContextKey][dim][expo_ctx_key] -> Set<String>`

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | JimDB 请求 | 数据源 |
| `keyPattern` / `keyPatternParamName` | string | 无 | JimDB 请求 | key 模板 |
| `valuePattern` / `valuePatternParamName` | string | 无 | value 解析 | 解析曝光记录 |
| `type` | string/int | `0` | value 解析 | 解析类型 |
| `timeout` | string/int | `0` | JimDB 请求 | 请求超时 |
| `batchSize` | string/int | `-1` | JimDB 请求 | 分批大小 |
| `filter_latest_gap` | long/string | `-1` | 写集合前 | 只保留最近时间窗口 |
| `expo_ctx_key` | string | 无 | context 写入 | 过滤集合 context key |
| `dim` | string | 无 | 字段抽取/context 写入 | `content` / `author` / `sku` |
| `author_expand_config` | object | 无 | 特殊分支 | 作者质量扩展过滤 |
| `author_high_quality_setting` | map | 无 | 特殊分支 | 作者分层时间窗口 |

## 真实执行逻辑

1. 父类解析 JimDB 公共字段。
2. 本类解析 `filter_latest_gap`、`expo_ctx_key`、`dim` 等字段。
3. 读取 `ProcessContext`。
4. 构造 `CommonJimDBInvoker` 查询 JimDB。
5. 按 `valuePattern` 解析成 `SimpleDoc`。
6. 如果配置了 `author_expand_config`，走作者扩展逻辑。
7. 否则根据 `filter_latest_gap` 过滤过旧记录。
8. 根据 `dim` 从 `SimpleDoc` 抽取要过滤的 id。
9. 写入 `contextData[expo_ctx_key]`。
10. 同步写入多维过滤总表 `paramFilterContextKey`。
11. emit `ProcessContext`。

## dim 字段

当前实现只识别：

| `dim` | 抽取字段 |
| --- | --- |
| `content` | `brItemId` |
| `author` | `brAuthorId` |
| `sku` | `brItemId` |

`dim=sku` 也取 `brItemId`，不是显式 sku 字段。这是高风险误解点。

## filter_latest_gap

如果 `filter_latest_gap > 0`：

```text
filterTS = System.currentTimeMillis() - filter_latest_gap
```

只保留 `brExpoTimeStamp == null` 或 `brExpoTimeStamp > filterTS` 的记录。

## 注意事项 / 已知疑点

- `dim=sku` 当前取 `brItemId`，见 [`../utils/代码行为疑点清单.md`](../utils/代码行为疑点清单.md)。
- `author_expand_config` 分支依赖额外配置，当前代码路径较脆，不建议作为通用稳定能力。
- 如果 `expo_ctx_key` 或 `dim` 为空，不会写入多维过滤表。

## 最小可用示例

```json
{
  "id": "filters_ROAM_realshow_expo",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.CommonExposureJimDBFetchProcessor",
  "option": {
    "dataSource": "dataSource/jimDb[cluster6]",
    "keyPattern": "realshow_expo_{uuid}",
    "valuePattern": "brItemId|brExpoTimeStamp,",
    "type": "2",
    "timeout": "40",
    "filter_latest_gap": "86400000",
    "expo_ctx_key": "filters_ROAM_realshow_expo",
    "dim": "content"
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "filters_ROAM_realshow_expo" }]
}
```
