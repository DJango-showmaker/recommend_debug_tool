# GenericMergeProcessor 策略功能说明

## 概述

`GenericMergeProcessor` 是一个通用的数据融合处理器，支持四种可配置策略，按以下顺序执行：

**执行流程**：去重 → 过滤 → 排序 → 配额

### 配置方式

#### 1. 静态配置（JSON文件）
在处理器配置中定义 `mergerConfig`：

```json
{
  "mergerConfig": {
    "deduplication": [
       { "CommonDeduplicationStrategy": { ... } }
    ],
    "filter": [
       { "CommonFilterStrategy": { ... } }
    ],
    "sort": [
       { "CommonSortStrategy": { ... } }
    ],
    "quota": [
       { "CommonQuotaStrategy": { ... } }
    ]
  }
}
```

#### 2. 动态覆盖（请求参数）
通过请求参数 `mergerStrategy` 实时覆盖：

```json
{
  "mergerStrategy": {
    "deduplication": { ... },
    "filter": { ... }
  }
}
```

**优先级**：请求参数 > 静态配置 > 默认行为

---

## 策略1：去重策略 (Deduplication)

### 功能说明
根据指定的去重键移除重复数据，保留首次出现的记录。

### 配置参数

| 参数名 | 类型 | 必填 | 默认值 | 说明 |
|--------|------|------|--------|------|
| `dedupKeys` | List<String> | 否 | `["recallItemKey"]` | 去重字段列表 |
| `sortConfig` | Object | 否 | `null` | 排序配置，用于在去重时决定保留哪条记录 |

### 去重策略中的排序功能

当使用 `sortConfig` 配置时，系统会在去重过程中应用排序规则。当发现重复记录时，会根据排序规则保留优先级最高的记录，而不是简单地保留第一条记录。

**sortConfig 结构**：
- `field`: 排序字段名
- `order`: 排序顺序，`"asc"` 表示升序，`"desc"` 表示降序（默认）
- `sortFields`: 多字段排序配置列表，每个元素包含 `field` 和 `order`
- `sortValueMapping`: 可选，字段值到可排序数值的映射，适用于字符串枚举值排序

### 场景演示

#### 场景1：默认去重（按 recallItemKey）
**配置**：
```json
{}
// 或
{ 
  "deduplication": [
    { "CommonDeduplicationStrategy": {} }
  ]
}
```

**输入数据**：
```json
[
  {"recallItemKey": "A", "score": 0.9},
  {"recallItemKey": "B", "score": 0.8},
  {"recallItemKey": "A", "score": 0.7} // 重复
]
```
**输出结果**：
```json
[
  {"recallItemKey": "A", "score": 0.9},
  {"recallItemKey": "B", "score": 0.8}
]
```
**说明**：保留了第一个出现的 "A"。

#### 场景2：按自定义单字段去重
**配置**：
```json
{
  "deduplication": [
    {
      "CommonDeduplicationStrategy": {
        "dedupKeys": ["skuId"]
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"skuId": "1001", "source": "s1"},
  {"skuId": "1002", "source": "s2"},
  {"skuId": "1001", "source": "s3"} // skuId重复
]
```
**输出结果**：
```json
[
  {"skuId": "1001", "source": "s1"},
  {"skuId": "1002", "source": "s2"}
]
```

#### 场景3：按多字段组合去重
**配置**：
```json
{
  "deduplication": [
    {
      "CommonDeduplicationStrategy": {
        "dedupKeys": ["skuId", "recallSource"]
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"skuId": "1001", "recallSource": "CF", "score": 0.9},
  {"skuId": "1001", "recallSource": "Hot", "score": 0.8}, // skuId重复但source不同，保留
  {"skuId": "1001", "recallSource": "CF", "score": 0.7}   // 完全重复，移除
]
```
**输出结果**：
```json
[
  {"skuId": "1001", "recallSource": "CF", "score": 0.9},
  {"skuId": "1001", "recallSource": "Hot", "score": 0.8}
]
```
**说明**：只有当 `skuId` 和 `recallSource` 同时相同时才视为重复。

#### 场景4：去重时按指定字段排序保留最优记录
**配置**：
```json
{
  "deduplication": [
    {
      "CommonDeduplicationStrategy": {
        "dedupKeys": ["skuId"],
        "sortConfig": {
          "field": "score",
          "order": "desc"
        }
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"skuId": "1001", "score": 0.7, "source": "A"},
  {"skuId": "1001", "score": 0.9, "source": "B"},
  {"skuId": "1002", "score": 0.8, "source": "C"}
]
```
**输出结果**：
```json
[
  {"skuId": "1001", "score": 0.9, "source": "B"},
  {"skuId": "1002", "score": 0.8, "source": "C"}
]
```
**说明**：虽然第一条记录先出现，但由于配置了按 `score` 降序排序，系统保留了分数更高的第二条记录。

#### 场景5：去重时按多字段排序
**配置**：
```json
{
  "deduplication": [
    {
      "CommonDeduplicationStrategy": {
        "dedupKeys": ["skuId"],
        "sortConfig": {
          "sortFields": [
            {"field": "priority", "order": "desc"},
            {"field": "score", "order": "desc"}
          ]
        }
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"skuId": "1001", "priority": 1, "score": 0.9, "source": "A"},
  {"skuId": "1001", "priority": 2, "score": 0.7, "source": "B"},
  {"skuId": "1001", "priority": 1, "score": 0.8, "source": "C"}
]
```
**输出结果**：
```json
[
  {"skuId": "1001", "priority": 2, "score": 0.7, "source": "B"}
]
```
**说明**：先按 `priority` 降序排序，优先级相同时再按 `score` 降序排序，最终保留优先级最高的记录。

#### 场景6：去重时按主播等级自定义顺序保留
**配置**：
```json
{
  "deduplication": [
    {
      "CommonDeduplicationStrategy": {
        "dedupKeys": ["authorId"],
        "sortConfig": {
          "sortFields": [
            {
              "field": "anchorLevel",
              "order": "asc",
              "sortValueMapping": {
                "s": 1,
                "a": 2,
                "b": 3,
                "c": 4
              }
            },
            {
              "field": "matchScore",
              "order": "desc"
            }
          ]
        }
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"authorId": "u1", "anchorLevel": "b", "matchScore": 0.95, "source": "A"},
  {"authorId": "u1", "anchorLevel": "s", "matchScore": 0.80, "source": "B"},
  {"authorId": "u2", "anchorLevel": "a", "matchScore": 0.70, "source": "C"}
]
```
**输出结果**：
```json
[
  {"authorId": "u1", "anchorLevel": "s", "matchScore": 0.80, "source": "B"},
  {"authorId": "u2", "anchorLevel": "a", "matchScore": 0.70, "source": "C"}
]
```
**说明**：`anchorLevel` 不按字符串自然顺序，而是先通过 `sortValueMapping` 映射成可比较值，再按 `order` 排序。这里配 `order: "asc"`，因此 `u1` 保留等级更高的 `"s"`。

---

## 策略2：过滤策略 (Filter)

### 功能说明
支持两类过滤：

- `CommonFilterStrategy`：按静态条件过滤，支持 11 种操作符和多条件 AND 逻辑
- `ContextSetFilterStrategy`：从 `ProcessContext` 的多维过滤集合中读取某个维度，按 item 字段做动态 include/exclude 过滤

### 配置参数

| 参数名 | 类型 | 必填 | 默认值 | 说明 |
|--------|------|------|--------|------|
| `filterConfig` | List<FilterCondition> | 否 | `[]` | 过滤条件列表（AND关系） |

**FilterCondition 结构**：

| 字段 | 类型 | 必填 | 说明 | 示例 |
|------|------|------|------|------|
| `field` | String | 是 | 字段名 | `"status"`, `"price"` |
| `op` | String | 是 | 操作符 | `"eq"`, `"gt"`, `"in"` 等 |
| `value` | Object | 否 | 比较值 | `2`, `"active"`, `[1,2,3]` |

### 支持的操作符
(参考上文列表: eq, neq, gt, gte, lt, lte, in, not_in, is_null, not_null, between)

### 场景演示

#### 场景1：单条件过滤
**配置**：
```json
{
  "filter": [
    {
      "CommonFilterStrategy": {
        "filterConfig": [
          {"field": "status", "op": "eq", "value": 1}
        ]
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"id": 1, "status": 1},
  {"id": 2, "status": 0},
  {"id": 3, "status": 1}
]
```
**输出结果**：
```json
[
  {"id": 1, "status": 1},
  {"id": 3, "status": 1}
]
```

#### 场景2：多条件AND过滤
**配置**：
```json
{
  "filter": [
    {
      "CommonFilterStrategy": {
        "filterConfig": [
          {"field": "status", "op": "eq", "value": 2},
          {"field": "price", "op": "gte", "value": 100},
          {"field": "price", "op": "lte", "value": 1000},
          {"field": "category", "op": "in", "value": [1, 2, 3]}
        ]
      }
    }
  ]
}
```

#### 场景3：复杂业务过滤
**配置**：
```json
{
  "filter": [
    {
      "CommonFilterStrategy": {
        "filterConfig": [
          {"field": "inStock", "op": "eq", "value": 1},
          {"field": "price", "op": "between", "value": [50, 500]},
          {"field": "brandId", "op": "not_in", "value": [100, 200, 300]},
          {"field": "deleteTime", "op": "is_null"}
        ]
      }
    }
  ]
}
```

> **提示**：字段名无需加 `extData.` 前缀。系统会优先匹配一级字段，若未找到则自动在 extData 中查找。

### 效果展示

**输入数据**：
```json
[
  {"skuId": "S001", "status": 2, "extData": {"price": 299, "inStock": 1}},
  {"skuId": "S002", "status": 1, "extData": {"price": 199, "inStock": 1}},
  {"skuId": "S003", "status": 2, "extData": {"price": 599, "inStock": 1}},
  {"skuId": "S004", "status": 2, "extData": {"price": 399, "inStock": 0}}
]
```

**配置**：
```json
{
  "filterConfig": [
    {"field": "status", "op": "eq", "value": 2},
    {"field": "inStock", "op": "eq", "value": 1},
    {"field": "price", "op": "lte", "value": 500}
  ]
}
```

**输出结果**：
```json
[
  {"skuId": "S001", "status": 2, "extData": {"price": 299, "inStock": 1}},  // ✓ 全部满足
  {"skuId": "S004", "status": 2, "extData": {"price": 399, "inStock": 0}}   // ✗ inStock=0 不满足
]
```

### `ContextSetFilterStrategy`

### 功能说明

从 `ProcessContext.contextData[ConstantsConfig.MULTI_FILTER_CONTEXT_KEY]` 中读取指定维度的所有过滤集合，合并成一个 `Set<String>`，再按 item 字段值执行过滤。

这类策略适合做：

- merge 阶段的动态黑名单兜底过滤
- 与 `BlacklistFetchProcessor` 联动的 `cid3` / `tag` 过滤
- 使用请求或曝光链路提前写入 context 的动态集合过滤

### 配置参数

| 参数名 | 类型 | 必填 | 默认值 | 说明 |
|--------|------|------|--------|------|
| `dimension` | String | 是 | 无 | 从 context 读取哪个过滤维度，如 `cid3`、`tag`、`sku` |
| `field` | String | 是 | 无 | 在 `BasicRecallItem` 上取哪个字段参与匹配，如 `cid3` |
| `mode` | String | 否 | `exclude` | `exclude` 表示命中过滤掉，`include` 表示只保留命中项 |

### 行为说明

- 策略会读取 `MULTI_FILTER_CONTEXT_KEY[dimension]`
- 会把该维度下所有来源的 `Set<String>` 合并
- 读取 item 的 `field` 值做匹配
- `field` 支持一级字段和 `extData` 字段
- 如果字段值是 `Collection` / 数组，会逐个元素匹配
- 如果字段值是 `String`，会按 `-` 切分后逐个匹配

### 场景演示：按 `cid3` 黑名单过滤

前提：

- 上游已有 `BlacklistFetchProcessor`
- 黑名单数据写入了 `MULTI_FILTER_CONTEXT_KEY["cid3"]`
- recall item 的 `extData.cid3` 已经存在

**配置**：

```json
{
  "filter": [
    {
      "ContextSetFilterStrategy": {
        "dimension": "cid3",
        "field": "cid3",
        "mode": "exclude"
      }
    }
  ]
}
```

**含义**：

- 从 context 里取 `cid3` 维度的所有过滤值
- item 上读取 `cid3`
- 命中则过滤掉

### 场景演示：静态过滤 + 动态 context 过滤同时生效

```json
{
  "filter": [
    {
      "CommonFilterStrategy": {
        "filterConfig": [
          {"field": "status", "op": "eq", "value": 2}
        ]
      }
    },
    {
      "ContextSetFilterStrategy": {
        "dimension": "cid3",
        "field": "cid3",
        "mode": "exclude"
      }
    }
  ]
}
```

说明：

- `filter` 本身支持配置多个策略实例
- 多个过滤策略按配置顺序串行执行
- 上例会先过滤 `status != 2` 的 item，再过滤命中 `cid3` 黑名单的 item

---

## 策略3：排序策略 (Sort)

### 功能说明
支持单字段、多字段、分支分组排序，以及字符串枚举值的自定义顺序排序，满足复杂业务场景。

### 配置参数

| 参数名 | 类型 | 必填 | 默认值 | 说明 |
|--------|------|------|--------|------|
| `sortConfig` | Object | 否 | `null` | 排序配置 |

**sortConfig 结构**：
- `sortFields`: 排序字段列表
- `branchField`: 分支字段名，用于先分组再排序
- `branchPriority`: 分支优先级配置

**sortFields 元素结构**：
- `field`: 排序字段名
- `order`: 排序顺序，`"asc"` 或 `"desc"`
- `sortValueMapping`: 可选，字段值到可排序数值的映射

### 场景演示

#### 场景1：默认排序（无配置）
**配置**：
```json
// 无需配置，或者空对象
{}
// 或
{ 
  "sort": [
    { "CommonSortStrategy": {} }
  ]
}
```

**输入数据**：
```json
[
  {"skuId": "A", "matchScore": 0.5},
  {"skuId": "B", "matchScore": 0.9}
]
```
**输出结果**：
```json
[
  {"skuId": "B", "matchScore": 0.9},
  {"skuId": "A", "matchScore": 0.5}
]
```
**说明**：默认按照 `matchScore` 降序排列。

#### 场景2：单字段排序（简单模式）
**配置**：
```json
{
  "sort": [
    {
      "CommonSortStrategy": {
        "sortConfig": {
          "field": "price",
          "order": "asc"
        }
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"skuId": "A", "price": 100},
  {"skuId": "B", "price": 50},
  {"skuId": "C", "price": 80}
]
```
**输出结果**：
```json
[
  {"skuId": "B", "price": 50},
  {"skuId": "C", "price": 80},
  {"skuId": "A", "price": 100}
]
```
**说明**：按照 `price` 字段升序排列。

#### 场景3：多字段排序
**配置**：
```json
{
  "sort": [
    {
      "CommonSortStrategy": {
        "sortConfig": {
          "sortFields": [
            {"field": "priority", "order": "desc"},  // 第一排序键
            {"field": "score", "order": "desc"}      // 第二排序键
          ]
        }
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"skuId": "A", "priority": 1, "score": 0.9},
  {"skuId": "B", "priority": 2, "score": 0.5},
  {"skuId": "C", "priority": 1, "score": 0.8}
]
```
**输出结果**：
```json
[
  {"skuId": "B", "priority": 2, "score": 0.5}, // 优先级最高
  {"skuId": "A", "priority": 1, "score": 0.9}, // 优先级同为1，score较高
  {"skuId": "C", "priority": 1, "score": 0.8}
]
```

**说明**：先按 `priority` 降序，再按 `score` 降序。

#### 场景4：按主播等级自定义顺序排序
**配置**：
```json
{
  "sort": [
    {
      "CommonSortStrategy": {
        "sortConfig": {
          "sortFields": [
            {
              "field": "anchorLevel",
              "order": "asc",
              "sortValueMapping": {
                "s": 1,
                "a": 2,
                "b": 3,
                "c": 4
              }
            },
            {
              "field": "matchScore",
              "order": "desc"
            }
          ]
        }
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"itemId": "1", "anchorLevel": "b", "matchScore": 0.95},
  {"itemId": "2", "anchorLevel": "s", "matchScore": 0.80},
  {"itemId": "3", "anchorLevel": "a", "matchScore": 0.70},
  {"itemId": "4", "anchorLevel": "c", "matchScore": 0.99}
]
```
**输出结果**：
```json
[
  {"itemId": "2", "anchorLevel": "s", "matchScore": 0.80},
  {"itemId": "3", "anchorLevel": "a", "matchScore": 0.70},
  {"itemId": "1", "anchorLevel": "b", "matchScore": 0.95},
  {"itemId": "4", "anchorLevel": "c", "matchScore": 0.99}
]
```
**说明**：`CommonSortStrategy` 与去重策略共用同一个排序比较器，因此同样支持 `sortValueMapping`。这里先把 `s/a/b/c` 映射为 `1/2/3/4`，再配 `order: "asc"`，整体顺序就是 `s > a > b > c`，同等级时再按 `matchScore` 排序。

#### 场景5：分支分组排序（无优先级）
**配置**：
```json
{
  "sort": [
    {
      "CommonSortStrategy": {
        "sortConfig": {
          "branchField": "source",
          "sortFields": [
            {"field": "score", "order": "desc"}
          ]
        }
      }
    }
  ]
}
```

**输入数据**：
(假设数据乱序进入)
```json
[
  {"skuId": "A", "source": "CF", "score": 0.8},
  {"skuId": "B", "source": "Hot", "score": 0.9}, // B在A后
  {"skuId": "C", "source": "CF", "score": 0.7}
]
```
**输出结果**：
```json
[
  // CF 分支 (因为A先于B出现，且CF组没有显式优先级，保持发现顺序)
  {"skuId": "A", "source": "CF", "score": 0.8},
  {"skuId": "C", "source": "CF", "score": 0.7},
  
  // Hot 分支
  {"skuId": "B", "source": "Hot", "score": 0.9}
]
```
**说明**：先按 `source` 分组，组内按 `score` 降序。由于没有配置分支优先级，组与组之间的顺序取决于数据流中该组第一个元素出现的顺序（LinkedHashMap保持插入顺序）。

#### 场景6：分支优先级 + 映射字段组内排序
**配置**：
```json
{
  "sort": [
    {
      "CommonSortStrategy": {
        "sortConfig": {
          "branchField": "source",
          "branchPriority": {
            "Hot": 1,
            "CF": 2
          },
          "sortFields": [
            {
              "field": "anchorLevel",
              "order": "asc",
              "sortValueMapping": {
                "s": 1,
                "a": 2,
                "b": 3,
                "c": 4
              }
            },
            {
              "field": "matchScore",
              "order": "desc"
            }
          ]
        }
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"itemId": "1", "source": "Hot", "anchorLevel": "b", "matchScore": 0.80},
  {"itemId": "2", "source": "Hot", "anchorLevel": "s", "matchScore": 0.70},
  {"itemId": "3", "source": "CF", "anchorLevel": "a", "matchScore": 0.95},
  {"itemId": "4", "source": "CF", "anchorLevel": "s", "matchScore": 0.60}
]
```
**输出结果**：
```json
[
  {"itemId": "2", "source": "Hot", "anchorLevel": "s", "matchScore": 0.70},
  {"itemId": "1", "source": "Hot", "anchorLevel": "b", "matchScore": 0.80},
  {"itemId": "4", "source": "CF", "anchorLevel": "s", "matchScore": 0.60},
  {"itemId": "3", "source": "CF", "anchorLevel": "a", "matchScore": 0.95}
]
```
**说明**：先按 `branchPriority` 决定分支顺序，`Hot` 组整体排在 `CF` 前；每个分支内部再按 `sortValueMapping` 排序，因此组内是 `s > a > b > c`，同等级时再按 `matchScore` 排序。

#### 场景7：分支优先级排序
**配置**：
```json
{
  "sort": [
    {
      "CommonSortStrategy": {
        "sortConfig": {
          "branchField": "source",
          "branchPriority": {
            "Hot": 1,     // 优先级最高
            "CF": 2,
            "New": 3
          },
          "sortFields": [
            {"field": "score", "order": "desc"}
          ]
        }
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"skuId": "A", "source": "New", "score": 0.9},
  {"skuId": "B", "source": "Hot", "score": 0.5},
  {"skuId": "C", "source": "CF", "score": 0.8}
]
```
**输出结果**：
```json
[
  {"skuId": "B", "source": "Hot", "score": 0.5}, // 优先级1
  {"skuId": "C", "source": "CF", "score": 0.8},  // 优先级2
  {"skuId": "A", "source": "New", "score": 0.9}  // 优先级3
]
```
**说明**：即使 "Hot" 的分数只有 0.5，但因为分支优先级最高，所以排在最前。

## 策略4：配额策略 (Quota)

### 功能说明
限制输出数量，支持总量限制和分维度配额。

### 配置参数

| 参数名 | 类型 | 必填 | 默认值 | 说明 |
|--------|------|------|--------|------|
| `quotaConfig` | List<QuotaRule> | 是 | - | 配额规则列表 |

**QuotaRule 结构**：

| 字段 | 类型 | 必填 | 说明 | 示例 |
|------|------|------|------|------|
| `dim` | String | 是 | 维度字段 | `"recallSource"`, `"category"` |
| `limit` | Integer/Map | 是 | 限额值 | `100` 或 `{"userCF": 20}` |

### 场景演示

#### 场景1：单维度限额
**配置**：
```json
{
  "quota": [
    {
      "CommonQuotaStrategy": {
        "quotaConfig": [
          {"dim": "category", "limit": 2} // 每个类目最多保留2个
        ]
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"id": 1, "category": "A"}, 
  {"id": 2, "category": "A"}, 
  {"id": 3, "category": "A"}, // A类满
  {"id": 4, "category": "B"}
]
```
**输出结果**：
```json
[
  {"id": 1, "category": "A"}, 
  {"id": 2, "category": "A"},
  {"id": 4, "category": "B"}
]
```

#### 场景2：分维度限制
**配置**：
```json
{
  "quota": [
    {
      "CommonQuotaStrategy": {
        "quotaConfig": [
          {
            "dim": "source",
            "limit": {
              "userCF": 1,
              "hot": 2
            }
          }
        ]
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"id": 1, "source": "userCF"},
  {"id": 2, "source": "userCF"}, // userCF满
  {"id": 3, "source": "hot"},
  {"id": 4, "source": "hot"},
  {"id": 5, "source": "hot"}     // hot满
]
```
**输出结果**：
```json
[
  {"id": 1, "source": "userCF"},
  {"id": 3, "source": "hot"},
  {"id": 4, "source": "hot"}
]
```

#### 场景3：多维度叠加限制
**配置**：
```json
{
  "quota": [
    {
      "CommonQuotaStrategy": {
        "quotaConfig": [
          {"dim": "authorId", "limit": 1}, // 每个作者最多1个
          {
            "dim": "source",
            "limit": {"hot": 1}          // hot渠道最多1个
          }
        ]
      }
    }
  ]
}
```

**输入数据**：
```json
[
  {"id": 1, "authorId": "U1", "source": "hot"},
  {"id": 2, "authorId": "U2", "source": "hot"},   // hot满
  {"id": 3, "authorId": "U1", "source": "cf"}     // U1满
]
```
**输出结果**：
```json
[
  {"id": 1, "authorId": "U1", "source": "hot"}
]
```

---

## 完整配置示例

### 场景：电商商品推荐

```json
{
  "mergerConfig": {
    "deduplication": [
      {
        "CommonDeduplicationStrategy": {
          "dedupKeys": ["skuId"]
        }
      }
    ],
    "filter": [
      {
        "CommonFilterStrategy": {
          "filterConfig": [
            {"field": "status", "op": "eq", "value": 2},
            {"field": "inStock", "op": "eq", "value": 1},
            {"field": "price", "op": "between", "value": [50, 2000]},
            {"field": "deleteTime", "op": "is_null"}
          ]
        }
      },
      {
        "ContextSetFilterStrategy": {
          "dimension": "cid3",
          "field": "cid3",
          "mode": "exclude"
        }
      }
    ],
    "sort": [
      {
        "CommonSortStrategy": {
          "sortConfig": {
            "branchField": "recallSource",
            "branchPriority": {
              "userProfile": 1,
              "itemCF": 2,
              "hotSale": 3
            },
            "sortFields": [
              {"field": "matchPriority", "order": "asc"},
              {"field": "ctr", "order": "desc"},
              {"field": "matchScore", "order": "desc"}
            ]
          }
        }
      }
    ],
    "quota": [
      {
        "CommonQuotaStrategy": {
          "quotaConfig": [
            {
              "dim": "recallSource",
              "limit": {
                "userProfile": 40,
                "itemCF": 30,
                "hotSale": 30
              }
            }
          ]
        }
      }
    ]
  }
}
```

### 处理流程

```
原始数据 (500条)
    ↓
[去重] 按skuId去重
    ↓ (450条)
[过滤] 上架、有货、价格区间、未删除
    ↓ (280条)
[排序] 按召回源分组 → 组内三级排序 → 按优先级合并
    ↓ (280条已排序)
最终输出
```
```

---

## 使用建议

| 策略 | 适用场景 | 注意事项 |
|------|---------|---------|
| **去重** | 多路召回融合 | 选择合适的去重键组合 |
| **过滤** | 业务规则筛选 | AND逻辑，条件顺序影响性能 |
| **排序** | 结果排序展示 | 分支优先级优于分数 |
| **配额** | 控制输出规模 | 在排序后执行，保证Top结果 |

## 性能优化

1. **过滤前置**：过滤条件尽早执行，减少后续处理数据量
2. **去重键选择**：避免使用高基数字段组合
3. **排序字段索引**：确保排序字段可高效访问
4. **配额合理性**：避免过小配额浪费前序处理资源
