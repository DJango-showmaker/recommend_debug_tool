# ParseExpoFromContextProcessor

## 一句话用途

从请求 `ext` 中按配置抽取曝光/过滤参数，整理成集合后写入 `ProcessContext`，同时把解析结果 emit 出去。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 过滤数据 / 上下文准备 |
| 流程位置 | `process_ctx -> ParseExpoFromContextProcessor -> Recall` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | 读取 `paramFilterContextKey` 的 recall 节点 |
| 作用边界 | 从请求参数写过滤集合，不请求外部服务，不生成 trigger 或 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/ParseExpoFromContextProcessor.java`
- 父类：`FlowProcessor`
- 输出类型：声明为 `Object`，实际可能 emit `Map` 或空 `List`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> ParseExpoFromContextProcessor -> recall过滤
```

它和 `RequestAnalysisProcessor` 的 `multiFilterParamKeys` 功能相近，但当前写出的数据结构不同，见注意事项。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：
  - 未配置 `multiFilterParamKeys` 时 emit 空 `List`，count 为 0。
  - 配置后 emit `Map<String, Set<String>>`。
- 读 context：`processContext.request.ext[filterKey]`。
- 写 context：`contextData["paramFilterContextKey"] -> Map<String, Set<String>>`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `multiFilterParamKeys` | map<string,list<string>> | `null` | 解析请求参数 | key 是过滤维度，value 是要从 request ext 中读取的字段列表 |

请求字段值支持：

- string：按英文逗号拆分。
- list：直接加入过滤集合。

## 真实执行逻辑

1. `doInitProcessorConfig()` 读取 `multiFilterParamKeys`。
2. `dataSetUp()` 声明输入 `ProcessContext`、输出 `Object`。
3. `doProcess()` 读取第 0 个 `ProcessContext`。
4. 配置为空时 emit 空 `List`。
5. 遍历 `multiFilterParamKeys`。
6. 对每个请求字段读取 `request.ext[filterKey]`。
7. string 用逗号拆分，list 直接加入。
8. 每个维度最终转成 `Set<String>`。
9. 写入 `contextData["paramFilterContextKey"]`。
10. emit 解析得到的 map。

## 注意事项 / 已知疑点

- 当前写入结构是 `Map<String, Set<String>>`，而 `RequestAnalysisProcessor` 和 `ExposureUtils` 常用结构是 `Map<String, Map<String, Set<String>>>`。这可能导致下游按多维过滤表读取时类型不匹配。
- 如果某个 `request.ext[filterKey]` 为 null，代码会走到 `obj.getClass()`，可能触发异常并交给 `FlowProcessor` 兜底。
- `dataSetUp()` 声明 emit 为 `Object`，实际配置为空时输出 `List`，配置存在时输出 `Map`。

## 最小可用示例

```json
{
  "id": "parse_expo_from_context",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.ParseExpoFromContextProcessor",
  "option": {
    "multiFilterParamKeys": {
      "content": ["expo_content_ids"],
      "sku": ["expo_sku_ids"]
    }
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "request_expo_filter" }]
}
```
