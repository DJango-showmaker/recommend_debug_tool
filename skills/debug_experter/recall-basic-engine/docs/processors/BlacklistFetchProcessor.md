# BlacklistFetchProcessor

## 一句话用途

从常驻的 `BlacklistDictManager` 中取一组黑名单 key 对应的过滤集合，并写入 `ProcessContext` 的多维过滤表，供后续召回过滤使用。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 过滤数据 / 上下文准备 |
| 流程位置 | `process_ctx -> BlacklistFetchProcessor -> Recall` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | `KVScanProcessor`、`KKVScanProcessor`、ES/HA3 等读取 `paramFilterContextKey` 的召回节点 |
| 作用边界 | 只把黑名单集合写入 context，不生成 trigger 或 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/BlacklistFetchProcessor.java`
- 父类：`FlowProcessor`
- 依赖组件：`BlacklistDictManager`
- 输出类型：`ProcessContext`

## 它在整张图里的位置

典型链路：

```text
process_ctx -> BlacklistFetchProcessor -> recall过滤
```

下游依赖它通常是顺序依赖：保证黑名单已经写入 `ProcessContext.contextData`。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是同一个 `ProcessContext`。
- 读 context：读取或创建 `contextData["paramFilterContextKey"]`。
- 写 context：`contextData["paramFilterContextKey"][dim][blacklistKey] -> Set<String>`。

`dim` 不来自 processor option，而来自 `BlacklistDictManager.getBlacklistDim(blacklistKey)`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `blacklistKeys` | list/string | 无 | 处理前 | 要写入的黑名单 key 列表；字符串按英文逗号拆分 |

本节点仍会走 `FlowProcessor` 通用开关、超时和异常兜底；除此之外没有业务 option。

## 真实执行逻辑

1. `dataSetUp()` 声明输入、输出都是 `ProcessContext`。
2. `doInitProcessorConfig()` 读取 `blacklistKeys`。
3. `doProcess()` 读取第 0 个输入 `ProcessContext`。
4. `blacklistKeys` 为空时直接透传 `ProcessContext`。
5. 优先使用测试注入的 `BlacklistDictManager`，否则从 Spring 取 bean。
6. bean 不存在时记录错误并透传 `ProcessContext`。
7. 获取或创建 `contextData["paramFilterContextKey"]`。
8. 遍历每个 blacklist key，向 manager 取 `dim` 和黑名单集合。
9. `dim` 为空时跳过该 key。
10. 黑名单集合为空时也写入空 set，用于保留结构或覆盖旧值。
11. emit `ProcessContext`。

## BlacklistDictManager 契约

`BlacklistDictManager` 自己维护 DUCC 配置和 JimDB 值缓存：

- DUCC key 固定为 `blacklist.dict.config`。
- meta 中维护 `blacklistKey -> dim/dataSource/jimdbKey/enabled/refreshIntervalMs`。
- JimDB value 按逗号拆成 set。
- processor 运行时只读 manager 缓存，不直接拼 JimDB 请求。

## 注意事项 / 已知疑点

- 如果 Spring 环境中没有 `BlacklistDictManager`，节点不会失败，只会透传 context。
- 如果某个 key 找不到 `dim`，该 key 会被跳过，不会写入过滤表。
- 这个节点写入的是多维过滤表，最终是否过滤取决于下游 recall 节点是否启用对应过滤维度。

## 最小可用示例

```json
{
  "id": "blacklist_filter",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.BlacklistFetchProcessor",
  "option": {
    "blacklistKeys": ["live_entry_recall_filter_sensitive_cid3"]
  },
  "depends": [{ "to": "process_ctx" }],
  "emits": [{ "to": "blacklist_filter_ctx" }]
}
```
