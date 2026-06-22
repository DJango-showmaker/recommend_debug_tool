# VideoCommonEsRecallProcessor

## 一句话用途

视频 ES 通用召回节点：支持多路 trigger 输入、按请求字段追加 matchName/filter，并对视频 tag 和 poolId 做输出修正。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / 视频 ES 召回 |
| 流程位置 | `process_ctx + Trigger -> VideoCommonEsRecallProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、`ConcatMultiTriggersProcessor`、视频行为 trigger |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、视频属性富化、Adapter |
| 作用边界 | 调 ES 生成视频 `BasicRecallItem`，不写 `ProcessContext` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/VideoCommonEsRecallProcessor.java`
- 父类：`CommonESRecallProcessor`
- Invoker：`VideoBoostESInvoker`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输入：第 1 个及之后匿名依赖都声明为 `MaterialItems`，但当前 `getTriggerItems()` 只读取第 1 个。
- 输出：第 0 个匿名 emit 是 `MaterialItems`。
- 读 context：`all_tag_num`、`index_name`、`matchNameFields` 指定字段、过滤字段、曝光过滤集合。
- 写 context：不写。

## 当前真正生效的 option 字段

除 ES 公共字段外，本类重点字段：

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `matchNameFields` | list | 空 | 请求前 | 从 context 取字段值追加到 `matchName`，并转为 request filter |
| `indexNameMapping` | map | 空 | 请求前 | 当未配 `matchNameFields` 时，用 context `index_name` 动态改 `indexName` |
| `triggerParamName` | string | 无 | ES filter/keyList | trigger 对应 ES 字段 |
| `isTriggerRequired` | boolean | null | invoker | trigger 为空是否空返回 |
| `triggerCount` | int/string | `-1` | trigger filter | 可被 context `all_tag_num` 覆盖 |
| `sourceIncludes` / `fieldMapping` | list/map | 空 | 返回解析 | 视频字段回填 |
| `filterByContent` / `filterBySku` | boolean | `true` | 输出过滤 | 曝光/负反馈过滤 |

## 真实执行逻辑

1. `dataSetUp()` 声明一个 `ProcessContext` 和多路 `MaterialItems` 输入。
2. `getProcessContext()` 取图级 context。
3. 如果配置 `matchNameFields`：
   - 从 context 读取这些字段并拼到 `matchName` 后面。
   - 为每个字段创建一个非必填的 `ESFilterItem`。
4. 如果未配置 `matchNameFields`：
   - 从 context 读取 `index_name`。
   - 通过 `indexNameMapping` 动态替换 `indexName`，并把映射后的 index 拼到 `matchName`。
5. 如果 context 中有 `all_tag_num`，覆盖 `triggerCount`。
6. 读取第 1 个匿名输入中的 trigger。
7. 用 `VideoBoostESInvoker` 查询 ES。
8. 转成 `BasicRecallItem` 后：
   - `tag` 字符串最多保留前 5 个逗号分隔值。
   - `pool_id` 字符串如果含逗号，只取第一个写入 `item.poolId`。
9. 过滤、分数转写并 emit。

## 注意事项 / 已知疑点

- 虽然声明了第 1 个之后的所有输入都是 `MaterialItems`，但当前代码只读取 `vertex.getAnonymousDependency(1)`。
- `matchNameFields` 会修改 `recallConfig.matchName`，实例复用时要注意运行期追加。
- `indexNameMapping` 只在没有 `matchNameFields` 时生效。
- `matchNameFields` 生成的 `ESFilterItem` 会追加到 `requestFilterItems`，同一字段已有过滤时会跳过重复添加。
