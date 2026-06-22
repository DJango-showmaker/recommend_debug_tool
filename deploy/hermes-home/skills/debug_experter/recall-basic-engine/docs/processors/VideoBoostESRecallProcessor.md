# VideoBoostESRecallProcessor

## 一句话用途

用 `VideoBoostESInvoker` 从 ES 拉视频召回，并按请求上下文中的 `all_tag_num` 动态覆盖 trigger 数量；返回 item 会把逗号分隔的 `pool_id` 截成第一个值。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / 视频 ES boost 召回 |
| 流程位置 | `process_ctx -> VideoBoostESRecallProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`，以及写入 context trigger 的节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、视频属性富化、Adapter |
| 作用边界 | 调 ES 生成视频 `BasicRecallItem`，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/VideoBoostESRecallProcessor.java`
- 父类：`CommonESRecallProcessor`
- Invoker：`VideoBoostESInvoker`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个匿名 emit 是 `MaterialItems`。
- 读 context：`all_tag_num`、trigger 相关配置、ES 过滤字段、曝光过滤集合。
- 写 context：不写。

本类的 `dataSetUp()` 不声明第 1 个 trigger 输入；如果需要 trigger，通常通过 `triggerParam` 从 context 解析。

## 当前真正生效的 option 字段

复用 `CommonESRecallProcessor` 字段，额外关注：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` | string | 无 | invoker 初始化 | ES 数据源 |
| `indexName` | string | 无 | ES 请求 | 查询 index |
| `pkField` | string | 无 | 返回解析 | 主键字段 |
| `sourceIncludes` / `fieldMapping` | list/map | 空 | 返回解析 | 视频字段回填 |
| `triggerParam` / `triggerParamName` | string | 无 | ES trigger filter | 从 context 解析 trigger 并构造 terms filter |
| `isTriggerRequired` | boolean | null | invoker | true 且 trigger 为空时空返回 |
| `triggerCount` | int/string | `-1` | trigger filter | 可能被 `all_tag_num` 覆盖 |
| `matchCount` / `matchCountParamName` | int/string | `-1` | ES size | 召回数量 |
| `filterByContent` / `filterBySku` | boolean | `true` | 输出过滤 | 曝光/负反馈过滤 |
| `transScoreExpr` | string | 无 | 输出前 | 分数重写 |

## 真实执行逻辑

1. 从图级 context 获取 `ProcessContext`。
2. 如果 context 中有 `all_tag_num`，写入 `recallConfig.triggerCount`。
3. 父类构造 `ESInvokeParam`。
4. `VideoBoostESInvoker` 构造 ES 查询。
5. 如果 `triggerParamName` 包含 `tag`，invoker 会按 triggerKey 频次和首次位置取前 N；否则按去重后的 triggerKey 取前 N。
6. 查询 ES 后转成视频 `BasicRecallItem`。
7. 如果 extData 中 `pool_id` 是逗号分隔字符串，只保留第一个作为 `item.poolId`。
8. 执行过滤、分数转写并 emit。

## 注意事项

- `all_tag_num` 会直接修改当前 `recallConfig.triggerCount`，同一 processor 实例复用时要注意运行期状态。
- `pool_id` 截断只影响强类型 `item.poolId`，原始 extData 是否保留取决于字段映射和后续处理。
- 对 tag 类 trigger，invoker 对同一 `jimKey` 最多取前 5 个 triggerKey 参与频次统计。
