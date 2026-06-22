# SearcherShardJsfRecallProcessor

## 一句话用途

调用分片版 Searcher JSF 召回服务，按轮询/随机策略选择分片，把分片信息和请求参数传给 Searcher shard invoker。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / Searcher 分片 JSF 召回 |
| 流程位置 | `process_ctx -> SearcherShardJsfRecallProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、写入 matchKey map 的 context 节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`RecallResultAdapterProcessor` |
| 作用边界 | 调分片 Searcher 服务生成 item，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/SearcherShardJsfRecallProcessor.java`
- 父类：`FlowProcessor`
- Invoker：`SearcherShardInvoker`、`SearcherAsyncShardInvoker`、`SearcherShardInvokerV3`
- 输出类型：`MaterialItems`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 named emit 是 `MaterialItems`。
- 读 context：`matchKey` 指向的 context map，以及 `SearcherJsfRecallProcessor.getParams()` 读取的请求字段。
- 写 context：不写。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `recallId` | string | 无 | invoker | Searcher 召回 ID |
| `jsfSource` | string | 无 | invoker | JSF 数据源 |
| `shardNum` | int | null | 分片选择 | random 降级选择分片数 |
| `sType` | int | null | invoker 分支 | `5` 走 `SearcherShardInvokerV3` |
| `timeout` | long | `180` | invoker / FlowProcessor | 同时设置 node timeout |
| `recallCount` | int | `2000` | 请求参数 | 召回数量 |
| `listenType` | string | `ducc` | 分片选择 | `zk` 时读 zk round robin |
| `lbType` | string | `roundRobin` | 分片选择 | `random` / 轮询 |
| `deliverMode` | int | 无 | invoker | 分发类型 |
| `materialType` | map | null | invoker | ptype 到 material type 映射 |
| `nprobe` | string/int | `"64"` | 仅解析 | 当前有效调用分支未传入 |
| `topK` | string/int | `"250"` | 仅解析 | 当前有效调用分支未传入 |
| `threshold` | string/int | `"1000"` | 仅解析 | 当前有效调用分支未传入 |
| `async` | boolean | `true` | 仅解析 | 当前有效调用分支实际看全局 JSF config |
| `itemWithAttr` | boolean | `false` | 仅解析 | 当前有效调用分支未传入 |
| `isOnlineCid3` | boolean | `false` | 仅解析 | 当前有效调用分支未传入 |
| `zkPath` | string | `""` | 分片选择 | zk 轮询路径 |

## 真实执行逻辑

1. 读取图级 `ProcessContext`。
2. 根据 `listenType` 和 `lbType` 从 `RoundRobinUtil` 选择分片：
   - `listenType=zk` 且 `lbType=random`：随机选 `shardNum` 个。
   - `listenType=zk` 其他：按 `zkPath` 选择 zk 分片。
   - 非 zk 且 `lbType=random`：随机选 `shardNum` 个。
   - 其他：普通轮询。
3. 把分片 map 按分片值 group 成 `partInfo`。
4. 合并 `matchKey` 指向的 context map。
5. 从全局配置读取 `jsfSource` 的 `JsfConfig`，用其中 `async` 决定同步/异步 invoker。
6. 如果 `sType == 5`，使用 `SearcherShardInvokerV3`。
7. 否则全局 JSF config 的 `async=true` 时使用 `SearcherAsyncShardInvoker`，否则使用 `SearcherShardInvoker`。
8. 请求参数复用 `SearcherJsfRecallProcessor.getParams()`。
9. 返回 `DataSet<Row>` 转成 `SimpleDoc`，包装 `MaterialItems` emit。

## 注意事项 / 已知疑点

- 配置里的 `async` 字段被解析，但实际分支看全局 `JsfConfig.isAsync()`。
- `nprobe`、`topK`、`threshold`、`itemWithAttr`、`isOnlineCid3` 等字段只在注释掉的旧分支里使用，当前有效分支未传入。
- `doProcess()` 捕获异常后返回 `-1`，不显式 emit 空 `MaterialItems`。
- `timeout` 会调用 `setNodeTimeOut(timeout)`，同时传给 shard invoker。
