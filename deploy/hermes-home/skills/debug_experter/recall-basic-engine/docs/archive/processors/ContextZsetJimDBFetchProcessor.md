# ContextZsetJimDBFetchProcessor

## 当前状态

这是历史/待核实文档。当前仓库的 `src/main/java` 中未找到同名 Java 类 `ContextZsetJimDBFetchProcessor`。

仓库里存在相关 invoker：

- `src/main/java/com/jd/gie/content/recall/basic/operator/jimdb/JimDbZRevRangeInvoker.java`
- `src/main/java/com/jd/gie/content/recall/basic/operator/utils/JimDbZRevRangeInvoker.java`

但没有找到对应 processor，因此不能把下面能力当作当前可直接配置的图节点使用。

## 历史意图

从 JimDB ZSet 拉一批上下文集合，写入 `ProcessContext`，用于曝光集这类过滤准备。

预期行为大致是：

1. 用 `ProcessContext` 占位符格式化 `keyPattern`。
2. 调用 `zRevRange(key, 0, limit - 1)`。
3. 把结果写入 `contextKey`。
4. 如果配了 `dim`，同步写入多维过滤总表。

## 历史 option 字段

| 字段 | 默认值 | 历史说明 |
| --- | --- | --- |
| `dataSource` | 无 | JimDB 数据源 |
| `keyPattern` | 无 | ZSet key 模板 |
| `contextKey` | 无 | 写入 `ProcessContext` 的 key |
| `limit` | `50` | `zRevRange` 上限 |
| `timeout` | `40` | 超时，单位毫秒 |
| `dim` | 无 | 配置后同步写到 `MULTI_FILTER_CONTEXT_KEY[dim][contextKey]` |

## 后续处理建议

如果需要这类能力，建议先确认：

- 是否有未提交或其他 module 中的同名 processor。
- 是否应该新增 processor 包装现有 `JimDbZRevRangeInvoker`。
- 是否应改用 `CommonExposureJimDBFetchProcessor` 或其他已存在 context 准备节点。

对应疑点记录见 [`../../utils/代码行为疑点清单.md`](../../utils/代码行为疑点清单.md)。
