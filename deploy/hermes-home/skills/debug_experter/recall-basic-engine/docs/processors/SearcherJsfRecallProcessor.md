# SearcherJsfRecallProcessor

## 一句话用途

调用 Searcher JSF 召回服务，把请求上下文、matchKey 聚合参数、扩展参数和业务配置组装成 searcher 请求，返回 `MaterialItems`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.RECALL` |
| 业务阶段 | 真正召回素材 / Searcher JSF 召回 |
| 流程位置 | `process_ctx -> SearcherJsfRecallProcessor -> Merge` |
| 典型上游 | `RequestAnalysisProcessor`、写入 matchKey map 的 context 节点 |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`RecallResultAdapterProcessor` |
| 作用边界 | 调 Searcher 服务生成新的 item，不写召回过滤 context；会写 `responseCode` |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/SearcherJsfRecallProcessor.java`
- 父类：`FlowProcessor`
- Invoker：`SearcherInvoker`
- 输出类型：`MaterialItems`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 named emit 是 `MaterialItems`。
- 读 context：`matchKey` 指向的 context map、`extParams`、`VECTOR_INFO`、请求 ext/extend/mixPoolId/extRecallParam 等。
- 写 context：`responseCode`，来自 searcher response code。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `p_c_match_key` / `P_C_MATCH_KEY` | list | 空 | 请求构造 | 从 context 读取多个 map 并合并到 params |
| `recallId` | string | 无 | invoker 初始化 | Searcher 召回 ID |
| `jsfSource` | string | 无 | invoker 初始化 | Searcher JSF 数据源 |
| `deliverMode` | int | 无 | invoker | 分发类型 |
| `materialType` | string(JSON) | 无 | invoker | ptype 到 material type 映射 |
| `recallCount` | int | null | 请求参数 | 召回数量 |
| `recallScale` | string/decimal | null | 请求参数 | 用 matchMap 中 `RECALL_TOTAL_NUM` 乘比例得到数量 |
| `bizParam` | object | 空 | 请求参数 | 先按 `bizId` 取子 map，再并入 params |
| `extParams` | list | 空 | 请求参数 | 从 context/request.extend/request.ext 读取指定字段 |
| `sceneType` | string | `scene` | 请求参数 | `live` 时 extRecallParam value 会按逗号转 list |

## 真实执行逻辑

1. 读取图级 `ProcessContext`。
2. 创建 `SearcherInvoker(jsfSource, recallId)`。
3. 注册 `postInvoke`，把 response code 写入 `contextData["responseCode"]`。
4. 从 `bizParam[bizId]` 取业务参数 map。
5. `processMatchKey()` 读取配置的多个 context key，每个值要求是 map，并合并成 `matchMap`。
6. 计算 `recallNum`：
   - 配了 `recallScale` 且 matchMap 有 `RECALL_TOTAL_NUM` 时，取 `RECALL_TOTAL_NUM * recallScale`。
   - 否则使用 `recallCount`。
7. `getParams()` 组装 searcher 请求：
   - requestId、pin、refId、uuid、debug、pageNum。
   - params 中写入 recallCount、areaIds、biz_id、ckLogSwitch、channel、type、forceBot、skuList、spuId、pool_id、ga_pool_id、mixPoolId、extRecallParam、client、clientVersion、commonFilter 等。
   - `VECTOR_INFO` 存在时写入 `queries`。
8. 调用 searcher。
9. 返回 `DataSet<Row>` 转成 `SimpleDoc`，再包装成 `MaterialItems` emit。

## 注意事项 / 已知疑点

- `materialType` 按字符串 JSON 解析；如果配置已经是 map，当前路径不兼容。
- `doProcess()` 捕获异常后返回 `-1`，不显式 emit 空 `MaterialItems`。
- `recallScale` 依赖 matchMap 中的 `RECALL_TOTAL_NUM`，字段缺失会回退 `recallCount`。
- `bizParam` 只取当前 `bizId` 下的子对象。
