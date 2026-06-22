# 参数解析与模板 Utils

## 一句话用途

解释 processor 读动态参数、做类型转换、路径取值和 JimDB key 模板替换时使用的工具。

## 覆盖类

- `RecallParamUtils`
- `StringFormatUtils`
- `StrUtils`（被 processor 选中的 JimDB invoker 使用，processor 源码直连的是外部同名类）
- `DataUtils`
- `ObjectMapperUtils`
- `ConvertUtil`（被 processor 选中的 JSF invoker 使用，processor 源码直连的是外部同名类）
- `RequestUtils`

## RecallParamUtils

这个类统一处理“配置字段 + 动态 paramName 覆盖”的常见模式。

| 方法 | 动态字段 | 静态回退 |
| --- | --- | --- |
| `getParamMatchCount()` | `matchCountParamName` | `matchCount` |
| `getParamTriggerCount()` | `triggerCountParamName` | `triggerCount` |
| `getParamTriggerCountPerKey()` | `triggerCountPerKeyParamName` | `triggerCountPerKey` |
| `getParamBehaviorCount()` | `behaviorCountParamName` | `behaviorCount` |
| `getParamBehaviorLimit()` | `behaviorLimitParamName` | `behaviorLimit` |
| `getMergeTopN()` | `mergeTopN` | 入参 defaultValue |

动态值读取失败、为空或格式错误时都会回退静态值。

数字转换支持 `Number` 和字符串；字符串会 trim 后用 `NumberUtils.parseNumber()`。Map 转换支持原生 Map，也支持 JSON 字符串。

## StringFormatUtils

这个类负责模板占位符替换，主要在 JimDB key 构造中使用。

### `format()`

用于普通 JimDB 召回 keyPattern。特点：

- 占位符值如果是逗号或分号分隔的字符串，会自动拆成多值。
- 多个多值占位符会做笛卡尔积，生成多个 key。
- `sourceMapList` 会同步记录每个 key 使用的占位符值，供后续 rowSource / keySource 使用。
- `ignoreNull=true` 时，空值会保留 `{xxx}`；否则替换成空字符串。
- map 中完全没有该 key 时，也会保留 `{xxx}`。

### `simpleFormat()`

用于 JimDB 属性查询这类单 item key：

- `{itemId}` 使用当前 item id。
- 其他占位符从 `RequestUtils.getContextData(processContext, key)` 读取。
- 找不到值时保留 `{xxx}`。
- 不支持 Collection 类型占位符。

这和普通召回 keyPattern 的行为不同：属性查询更容易把未替换的 `{xxx}` 原样带到 JimDB key。

## StrUtils

`StrUtils` 是轻量 split 工具：

- `splitByChar()` 按单字符分隔。
- `splitByStr()` 按字符串分隔。
- 空字符串返回空列表。
- 不做 trim，也不丢弃空片段。

JimDB value 解析中使用它可以减少正则 split 的开销。

## DataUtils

当前 processor 主要在 `FormatTransProcessor` 中使用。

`getValueByPath(root, "a.b.c")` 支持：

- Map 逐层取值。
- 普通对象反射取字段。
- 当前对象是 JSON 字符串时，尝试 parse 成 JSON object 再取字段。
- 可选 cache 保存中间路径结果。

取不到字段、解析失败或中间值为空时返回 null。

`randomSample(list, n)` 用随机索引抽样，不全量 shuffle；`n >= size` 时返回 list 拷贝。

`fillCoverSkuInfo()` 会在 Row 上补 `cover_sku` 和 `sku_weight_light`，当前 processor 文档中很少直接依赖。

## ObjectMapperUtils

提供两个 Jackson mapper：

- `mapper`：忽略未知字段。
- `OBJECT_MAPPER`：忽略未知字段和空 bean，非默认值序列化，并注册 `EnumDeserializer`。

`convertObj()` 主要给 trace 日志使用：能 JSON 序列化就输出 JSON，失败时回退 `toString()`。

## ConvertUtil

本地 `ConvertUtil` 提供容错类型转换：

- `toStr()`：List 会按逗号拼接。
- `toClass()`：目标类型已匹配则直接返回；Map 用 Hutool mapToBean；其他对象先转 JSON 再转目标类。
- `toMapValueClass()`：转换 Map 的 value 类型。
- `toInt()`、`toLong()`、`toNumber()` 等：解析失败回默认值。
- `toList()` 等集合转换方法在文件后半部分提供给 JSF invoker 使用。

注意同名冲突：`SearcherJsfRecallProcessor` 源码里直接使用的是外部 `com.jd.ninen.util.ConvertUtil`，不是这个本地类。

## RequestUtils

详见 [`框架日志与监控Utils`](框架日志与监控Utils.md)。参数解析场景下要重点记住：

- `a.b` 只支持从 `a` 的 Map 中取一层 `b`。
- `getContextData()` 只读 `contextData`，不走 `ProcessContextUtil` 的请求参数兼容逻辑。
- invoker 中常通过 `RequestUtils.getRequestContext()` 取当前 request context。

## 注意事项

- 动态 count 解析失败不会报错中断，只回退静态值。
- `StringFormatUtils.format()` 多值占位符会生成多 key，容易放大请求量。
- `simpleFormat()` 找不到值时保留 `{xxx}`，排查 JimDB 属性 key 时要特别看最终 key。
- `DataUtils.getValueByPath()` 会吞掉反射和 JSON 解析异常，结果表现为 null。
