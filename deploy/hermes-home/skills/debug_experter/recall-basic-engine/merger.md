# 通用召回融合处理器 (Generic Merger Processor) 文档

## 1. 核心目标
构建一个高度灵活的通用融合处理器 `GenericMergeProcessor`，通过"统一策略接口"实现可配置的去重、过滤、排序和配额逻辑。该方案支持基于请求上下文（`ProcessContext`）动态配置，并引入 **MVEL 表达式** 以支持运行时自定义复杂规则，无需修改代码。

### 1.1 核心特性

✨ **主要特性**：
- **统一接口设计**：所有策略统一实现 `MergerStrategy` 接口，输入输出都为 `List<BasicRecallItem>`
- **多策略架构**：每个策略类型（去重/过滤/排序/配额）可以配置多个策略实例，依次执行 ✨
- **优化流程顺序**：处理顺序为 **去重 → 过滤 → 排序 → 配额**
- **简化配置管理**：所有配置从 `ProcessContext` 动态获取，无需复杂的反射实例化
- **表达式驱动**：支持 MVEL 表达式实现复杂业务逻辑


## 2. 核心架构
数据流向设计如下：所有配置随请求进入 `ProcessContext`，驱动处理器和策略执行。

```mermaid
graph TD
    A[Request] -->|携带配置| B(ProcessContext)
    B --> C[GenericMergeProcessor]
    C -->|顺序执行| D{策略流程}
    
    D -->|1. 去重| E[CommonDeduplicationStrategy]
    E -->|2. 过滤| F[CommonFilterStrategy]
    F -->|3. 排序| G[CommonSortStrategy]
    G -->|4. 配额| H[CommonQuotaStrategy]
    
    subgraph "统一接口 MergerStrategy"
        E -.-|execute| E1[List → List]
        F -.-|execute| F1[List → List]
        G -.-|execute| G1[List → List]
        H -.-|execute| H1[List → List]
    end
    
    H --> I[结果列表]
```

## 3. 统一接口设计

### 3.1 MergerStrategy 接口

所有策略实现统一接口：

```java
public interface MergerStrategy {
    /**
     * 执行策略处理
     * @param items 输入的召回结果列表
     * @param context 处理上下文
     * @return 处理后的结果列表
     */
    List<BasicRecallItem> execute(List<BasicRecallItem> items, ProcessContext context);
    
    /**
     * 获取策略类型
     */
    StrategyType getType();
}
```

### 3.2 策略类型枚举

```java
public enum StrategyType {
    DEDUPLICATION,  // 去重
    FILTER,         // 过滤
    SORT,           // 排序
    QUOTA           // 配额
}
```

## 4. 处理流程

处理流程按以下固定顺序执行：

1. **去重 (Deduplication)** - 移除重复项
2. **过滤 (Filter)** - 过滤不符合条件的项
3. **排序 (Sort)** - 对结果排序
4. **配额 (Quota)** - 应用配额限制

所有策略的配置优先级统一为：
1.  **MVEL 表达式** (`*Expr`): 灵活度最高，支持逻辑运算
2.  **结构化配置** (`*Config` / `*Map`): 简单易用，支持常见场景
3.  **默认行为**: 兜底逻辑，保证稳定性

## 5. 策略配置说明

### 5.1 通用去重 (`CommonDeduplicationStrategy`)

**配置项**：
*   **MVEL 表达式**: `dedupExpr` (从 Context 获取)
    *   示例: `"item.getFieldValue('source') + '_' + item.recallItemKey()"`
*   **参数配置**: `dedupKeys` (List, 从 Context 获取)
    *   示例: `['cate3', 'brand']` (按类目+品牌去重)
*   **默认行为**: 使用 `recallItemKey` 全局去重

**注意事项**：
- ⚠️ 去重在最前面执行，保留遇到的第一个元素
- 相同去重key的后续元素会被丢弃

### 5.2 通用过滤 (`CommonFilterStrategy`)

**配置项**：
*   **MVEL 表达式**: `filterExpr` (从 Context 获取)
    *   示例: `"matchScore > 10 && item.getFieldValue('stock') > 0"`
*   **参数配置**: `filterMap` (Map, 从 Context 获取)
    *   示例: `{"status": "1"}` (仅保留 status=1 的项)
*   **默认行为**: 全部通过 (Pass All)

**注意事项**：
- 表达式返回 `true` 的项会被保留
- 过滤在去重之后、排序之前执行

### 5.3 通用排序 (`CommonSortStrategy`)

**配置项**：
*   **MVEL 表达式**: `sortExpr` (从 Context 获取)
    *   示例: `"matchScore * (item.getFieldValue('boost') != null ? 2.0 : 1.0)"` (加权排序)
*   **参数配置**: `sortConfig` (Map, 从 Context 获取)
    *   属性: `field` (字段名), `order` ("asc"/"desc")
*   **默认行为**: 按 `matchScore` 降序 (Desc)

**注意事项**：
- ⚠️ MVEL 表达式返回值越大，排序时越靠前（自动降序）
- 排序在过滤之后、配额之前执行

### 5.4 通用配额 (`CommonQuotaStrategy`)

**配置项**：
*   **配置 Key**: `quotaConfig` (List<Map>, 从 Context 获取)
*   **规则属性**:
    *   `dimExpr` (MVEL): 自定义维度公式，如 `"item.getFieldValue('type')"`
    *   `dim`: 简单字段维度（`dimExpr` 优先）
    *   `limit`: 该维度的最大数量
*   **默认行为**: 无配额限制

**示例配置**：
```json
{
  "quotaConfig": [
    {
      "dimExpr": "item.getFieldValue('category')",
      "limit": 5
    },
    {
      "dim": "total",
      "limit": 20
    }
  ]
}
```

## 7. 多策略架构 ✨

### 9.1 架构说明

`GenericMergeProcessor` 支持为每个策略类型配置多个策略实例，这些策略会按照添加顺序依次执行，形成处理链。

**使用场景**：
- 需要进行多次去重（例如：先按SKU去重，再按品牌去重）
- 需要应用多个过滤条件（例如：先过滤库存，再过滤价格，再过滤类目）
- 需要多级排序（例如：先按类目排序，再按分数排序）
- 需要多维配额（例如：先限制品牌配额，再限制类目配额，最后限制总量）

### 9.2 API 方法

#### addStrategy(MergerStrategy strategy)
追加策略到指定类型的策略列表末尾。

```java
GenericMergeProcessor processor = new GenericMergeProcessor();

// 添加第一个去重策略：按SKU去重
MergerStrategy skuDedup = new CommonDeduplicationStrategy(); // 配置dedupExpr="skuId"
processor.addStrategy(skuDedup);

// 添加第二个去重策略：按品牌去重
MergerStrategy brandDedup = new CommonDeduplicationStrategy(); // 配置dedupExpr="brand"
processor.addStrategy(brandDedup);
```

#### setStrategies(StrategyType type, List<MergerStrategy> strategyList)
替换指定类型的所有策略。

```java
// 完全自定义过滤策略链
List<MergerStrategy> filterStrategies = Arrays.asList(
    new StockFilterStrategy(),
    new PriceFilterStrategy(),
    new CategoryFilterStrategy()
);
processor.setStrategies(StrategyType.FILTER, filterStrategies);
```

### 9.3 执行顺序

多个策略按照以下规则执行：

1. **策略类型顺序**：固定为 去重 → 过滤 → 排序 → 配额
2. **同类型策略顺序**：按照添加到列表的顺序依次执行
3. **数据流向**：前一个策略的输出作为下一个策略的输入

```
输入数据
  ↓
去重策略1 → 去重策略2 → ... → 去重策略N
  ↓
过滤策略1 → 过滤策略2 → ... → 过滤策略M
  ↓
排序策略1 → 排序策略2 → ... → 排序策略P
  ↓
配额策略1 → 配额策略2 → ... → 配额策略Q
  ↓
输出结果
```

### 9.4 使用示例

#### 示例 1：多次去重

```java
// 场景：先按SKU去重，再按品牌去重
GenericMergeProcessor processor = new GenericMergeProcessor();

// 第一步：按SKU去重（保留分数最高的）
// 通过配置 dedupExpr = "item.getFieldValue('skuId')"

// 第二步：按品牌去重（每个品牌只保留一个）
// 通过配置 dedupExpr = "item.getFieldValue('brand')"
```

**配置示例**：
```json
{
  "dedupExpr": "item.getFieldValue('skuId')"
}
```

> **注意**：当前默认策略从 Context 读取配置，如需多个不同配置的策略实例，需要实现自定义策略类。

#### 示例 2：多级过滤

```java
// 场景：逐步过滤，每步记录日志
// 1. 过滤库存<0的商品
// 2. 过滤价格<10的商品  
// 3. 过滤特定类目的商品
```

**配置示例**：
```json
{
  "filterExpr": "item.getFieldValue('stock') > 0 && item.getFieldValue('price') >= 10 && item.getFieldValue('category') != 'excluded_cat'"
}
```

> **提示**：可以将多个条件合并到一个表达式中，也可以分成多个策略实例以便分别记录日志。

#### 示例 3：多维配额

```java
// 场景：
// 1. 每个品牌最多3个
// 2. 每个类目最多5个
// 3. 总数最多20个
```

**配置示例**：
```json
{
  "quotaConfig": [
    {
      "dimExpr": "item.getFieldValue('brand')",
      "limit": 3
    },
    {
      "dimExpr": "item.getFieldValue('category')",
      "limit": 5
    },
    {
      "dim": "total",
      "limit": 20
    }
  ]
}
```

> **注意**：`CommonQuotaStrategy` 已支持多维配额，无需配置多个策略实例。

## 8. MVEL 变量支持

在 MVEL 表达式中，可以直接使用以下变量：

| 变量名 | 类型 | 说明 |
| :--- | :--- | :--- |
| `item` | `BasicRecallItem` | 召回结果项对象 |
| `recallItemKey` | `String` | `item.recallItemKey()` 的快捷引用 |
| `matchScore` | `double` | `item.matchScore()` 的快捷引用 |
| `extData` | `Map` | `item.extData()` 的快捷引用 |

## 9. 真实案例演示

### 9.1 场景描述

假设我们有一个电商召回场景，需要处理包含促销福袋信息的商品数据。

### 9.2 原始数据结构

```json
[
  {
    "recallItemKey": "8_10001",
    "matchScore": 80.0,
    "extData": {
      "luckBagList": [
        { "totalAmount": 10.0, "couponKeyType": 1, "discountAmount": 2.0 }
      ],
      "activityStatus": 2,
      "skuId": 10001
    }
  },
  {
    "recallItemKey": "8_10001",
    "matchScore": 70.0,
    "extData": {
      "luckBagList": [
        { "totalAmount": 5.0, "couponKeyType": 1, "discountAmount": 1.0 }
      ],
      "activityStatus": 2,
      "skuId": 10001
    }
  },
  {
    "recallItemKey": "8_10002",
    "matchScore": 60.0,
    "extData": {
      "luckBagList": [],
      "activityStatus": 0,
      "skuId": 10002
    }
  }
]
```

### 9.3 业务需求

1. **去重**: 对同一个商品 (`skuId`)，保留最先遇到的
2. **过滤**: 剔除状态无效 (`activityStatus != 2`) 或福袋为空的商品
3. **排序**: 按照首个福袋的金额 (`totalAmount`) 降序排列
4. **配额**: 限制每种券类型 (`couponKeyType`) 最多5个

### 9.4 配置示例

```json
{
  "dedupExpr": "item.getFieldValue('skuId')",
  
  "filterExpr": "item.getFieldValue('activityStatus') == 2 && item.getFieldValue('luckBagList') != null && item.getFieldValue('luckBagList').size() > 0",
  
  "sortExpr": "item.getFieldValue('luckBagList') != null && item.getFieldValue('luckBagList').size() > 0 ? item.getFieldValue('luckBagList')[0]['totalAmount'] : 0.0",
  
  "quotaConfig": [
    {
      "dimExpr": "item.getFieldValue('luckBagList') != null && item.getFieldValue('luckBagList').size() > 0 ? item.getFieldValue('luckBagList')[0]['couponKeyType'] : 'default'",
      "limit": 5
    }
  ]
}
```

### 9.5 处理流程

| Item | 1. 去重 | 2. 过滤 | 3. 排序分 | 4. 配额 | 最终 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `8_10001 (A)` | **保留** (skuId 首次) | **通过** (Status=2, List>0) | 10.0 | **保留** | ✅ |
| `8_10001 (B)` | **丢弃** (skuId 重复) | - | - | - | ❌ |
| `8_10002` | **保留** | **拒绝** (Status=0) | - | - | ❌ |

### 9.6 最终输出

```json
[
  {
    "recallItemKey": "8_10001",
    "matchScore": 80.0,
    "extData": {
      "luckBagList": [
        { "totalAmount": 10.0, "couponKeyType": 1, "discountAmount": 2.0 }
      ],
      "activityStatus": 2,
      "skuId": 10001
    }
  }
]
```

## 10. 复杂数据结构处理指南

### 12.1 访问嵌套列表

对于包含嵌套列表的复杂数据，MVEL 提供了灵活的访问方式：

**示例数据**：
```json
{
  "extData": {
    "luckBagList": [
      { "totalAmount": 10.0, "couponKeyType": 1 }
    ]
  }
}
```

**访问方式**：
1. **获取 List**: `item.getFieldValue('luckBagList')`
2. **访问元素**: `item.getFieldValue('luckBagList')[0]`
3. **访问属性**: `item.getFieldValue('luckBagList')[0]['totalAmount']` 或 `item.getFieldValue('luckBagList')[0].totalAmount`

### 12.2 空值保护

在复杂的链式调用中，务必先判空：

```java
// ✅ 推荐：完整的空值保护
"item.getFieldValue('luckBagList') != null && item.getFieldValue('luckBagList').size() > 0 ? item.getFieldValue('luckBagList')[0]['totalAmount'] : 0.0"

// ❌ 不推荐：可能抛出 NullPointerException
"item.getFieldValue('luckBagList')[0]['totalAmount']"
```

### 12.3 常用模式

**检查列表非空**：
```java
"list != null && list.size() > 0"
```

**三元表达式**：
```java
"condition ? valueIfTrue : valueIfFalse"
```

**逻辑组合**：
```java
"field1 > 10 && field2 == 'active' || field3 != null"
```

## 11. 测试验证

*   **单元测试**: `CommonStrategyTest` 覆盖了所有策略的 MVEL 表达式解析、参数回退逻辑及默认行为
*   **集成测试**: `GenericMergeProcessorTest` 验证了处理器与策略的集成流程
*   **测试覆盖**: 100% 策略覆盖，包括边界情况和异常处理

## 12. 最佳实践

### 12.1 配置优先级

1. **优先使用 MVEL 表达式**：适用于复杂逻辑
2. **简单场景用参数配置**：如固定字段过滤
3. **依赖默认行为**：对于标准场景

### 12.2 性能建议

1. **去重优先**：将去重放在第一步可减少后续处理数据量
2. **表达式优化**：避免在表达式中进行重复计算
3. **合理配额**：使用配额限制最终输出大小

### 12.3 调试建议

1. **分步验证**：逐个策略测试配置
2. **日志输出**：观察每个阶段的数据变化
3. **异常处理**：MVEL 表达式要做好空值保护

## 13. 常见问题

### Q1: 如何调整处理顺序？
A: 当前顺序（去重→过滤→排序→配额）是固定的，这是经过优化的最佳实践顺序。

### Q2: MVEL 表达式支持哪些操作？
A: 支持常见的 Java 操作，包括：
- 算术运算：`+`, `-`, `*`, `/`
- 比较运算：`>`, `<`, `>=`, `<=`, `==`, `!=`
- 逻辑运算：`&&`, `||`, `!`
- 三元表达式：`? :`
- 方法调用：`.method()`
- 数组/列表访问：`[index]`

### Q3: 如何处理多维配额？
A: 在 `quotaConfig` 中配置多个规则，每个规则独立生效：
```json
{
  "quotaConfig": [
    { "dimExpr": "item.getFieldValue('brand')", "limit": 3 },
    { "dimExpr": "item.getFieldValue('category')", "limit": 5 },
    { "dim": "total", "limit": 20 }
  ]
}
```
