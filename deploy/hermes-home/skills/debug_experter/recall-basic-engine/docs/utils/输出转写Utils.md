# 输出转写 Utils

## 一句话用途

解释 processor 在格式转换、adapter 输出、维度转写时用到的本地数据读取和 clone 工具。

## 覆盖类

- `LocalDocUtils`
- `RecallUtils`
- `RowUtils`

## LocalDocUtils

`LocalDocUtils.getDocProperty(SimpleDoc item, String fieldName)` 用在 `FormatTransProcessor` 的 `SimpleDoc` 路径取值。

支持两种形式：

| fieldName | 行为 |
| --- | --- |
| `a` | 先直接 `item.getFieldValue("a")` |
| `a.b` | 把 `a` 解析成 `BasicRecallFieldNameEnums`；如果该字段类型是 `MatchDocs`，且只有一个子 doc，则递归读取 `b` |

限制：

- 只按点号拆成两段。
- 只有 `MatchDocs<SimpleDoc>` 且子 doc 数量等于 1 时才递归。
- 解析不到枚举或字段为空时返回 null。

## RecallUtils

`RecallUtils` 只做浅层 clone：

- `cloneItem(Item)`
- `cloneRecallItemInner(RecallItemInner)`
- `cloneRecallItem(RecallItem)`

Map 字段会 new 一个 `HashMap`，但 Map 里的 value 不深拷贝。嵌套对象只对当前方法显式处理的对象做 clone。

当前主要用于 `AdaptorResultDimTransProcessor`，避免在维度转写时直接改原 `RecallItem` 对象。

## RowUtils

`RowUtils` 是老 Row 模型的字段读取工具，当前 processor 直接使用点主要在 `RecallResultAdapterProcessor`。

### deliverMode

adapter 中会读取：

```text
item.extData[RowUtils.DELIVER_MODE]
```

常量值是：

```text
deliverMode
```

这意味着上游如果希望 adapter 输出 deliverMode，通常要把该字段写进 `BasicRecallItem.extData`。

### getPropertyAsStringList

`RowUtils.getPropertyAsStringList()` 支持：

- 普通 `FieldNameEnum` 字段按字段类型转 List。
- `DataSet<Row>` 且只有一个子 Row 时递归读取二级字段。
- 若传入 `mappedValue`，会对结果做值映射并去重。

它还内置了一些业务字段别名：

| 字段 | 行为 |
| --- | --- |
| `productWords` | 从 `ContentRecSkuViewType.product_word` 拆逗号 |
| `newProductWords` | 从 `ContentRecSkuViewType.pw3_ids` 拆逗号 |
| `normalItem` | `deliverMode == 0` 时输出 1 |
| `whitelistItem` | `deliverMode == 6` 时输出 6 |
| `cid3Expo` | 部分店铺直播场景从首个 sku row 取 cid3 |

`ROW_COMPARATOR` 先比较 `ext_priority_arr`，再比较 priority，最后按 score 倒序，可用于老 Row 排序逻辑。

## 注意事项

- `LocalDocUtils` 不支持任意深度路径，也不支持多子 doc 的 MatchDocs。
- `RecallUtils` 是浅层 clone，不适合当作完全隔离的深拷贝。
- `RowUtils` 面向老 Row / FieldNameEnum 模型，和 `BasicRecallItem.extData` 之间没有自动映射；adapter 要读到字段，通常需要上游显式写 extData。
