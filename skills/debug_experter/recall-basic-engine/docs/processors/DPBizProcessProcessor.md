# DPBizProcessProcessor

## 一句话用途

点评业务前置 context 处理节点：根据经纬度写 geohash，根据区域参数拆省市区街道，并按 tab 选择点评业务 poolId。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 过滤数据 / 上下文准备 / 点评业务参数整理 |
| 流程位置 | `process_ctx -> DPBizProcessProcessor -> Trigger/Recall` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | 读取 `geohash_*`、地域字段或 `dp_biz_pool_id` 的 trigger/recall 节点 |
| 作用边界 | 只写 `ProcessContext` 辅助字段，不生成 trigger 或 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/dianping/DPBizProcessProcessor.java`
- 父类：`FlowProcessor`
- 输出类型：`ProcessContext`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个匿名 emit 是同一个 `ProcessContext`。
- 读 context：`latitude`、`longitude`、`areaIds`、`area`、`dianping_tab_pools`、`tab`。
- 写 context：
  - `geohash_3`、`geohash_4`、`geohash_5`
  - `province_id`、`city_id`、`county_id`、`street_id`
  - `dp_biz_pool_id`

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dp_zxs_cities` | list<string> | 无 | 地域处理 | 直辖市 province id 集合 |

## 真实执行逻辑

`bizProcess()` 顺序执行三段：

1. `preProcessGeoHash()`
   - 从 context 读取 `latitude` 和 `longitude`。
   - 两者都非空时分别计算 3/4/5 位 geohash。
   - 写入 `geohash_3`、`geohash_4`、`geohash_5`。
2. `preProcessArea()`
   - 优先读取 `areaIds` 并强转为 `List<String>`。
   - 没有 `areaIds` 时读取 `area`，按 `_` 拆分。
   - 只有列表长度为 4 时才写省市区街道。
   - 如果第 0 位是直辖市，写 `province_id=0`、`city_id=第0位`、`county_id=第1位`、`street_id=第2位`。
   - 非直辖市时按 `province/city/county/street` 写 4 个字段。
3. `preProcessMixPools()`
   - 从 context 读取 `dianping_tab_pools`，要求是 `Map<String,Object>`。
   - 从 context 读取 `tab`。
   - 用 `tabPools[tab]` 得到 poolId。
   - 写入 `dp_biz_pool_id`。

## 注意事项 / 已知疑点

- `dp_zxs_cities` 缺失时 `new HashSet<>((List<String>) null)` 会触发异常，配置必须提供。
- `areaIds` 被强转为 `List<String>`；如果上游传字符串会异常，只有 `area` 字段支持 `_` 拆分。
- 直辖市分支只写到第 2 位作为 `street_id`，长度为 4 时第 3 位不会被使用。
- `dianping_tab_pools[tab]` 为空时仍会把 null 写入 `dp_biz_pool_id`。
