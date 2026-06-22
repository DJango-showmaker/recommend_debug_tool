# ES查询构建工具

一个易用的Elasticsearch查询构建工具。

## 设计理念

- **灵活扩展**：支持动态添加值，适应各种查询场景
- **模块化设计**：支持独立构建查询条件，便于复用和组合

## 快速开始

### 基本用法

```java
// 最简单的查询
EsQuery query = EsQuery.create()
    .must(EsCriteria.eq("id", 123L))
    .must(EsCriteria.in("status", Arrays.asList(1, 2, 3)))
    .page(1, 20)
    .orderByDesc("createTime");

SearchSourceBuilder builder = EsQueryBuilder.build(query);
```

### 支持的操作类型

| 操作类型 | 方法 | 说明 |
|---------|------|------|
| 等于 | `EsCriteria.eq(fieldName, value)` | 精确匹配 |
| 包含 | `EsCriteria.in(fieldName, values)` | IN查询 |
| 不包含 | `EsCriteria.notIn(fieldName, values)` | NOT IN查询 |
| 大于 | `EsCriteria.gt(fieldName, value)` | 范围查询 |
| 大于等于 | `EsCriteria.gte(fieldName, value)` | 范围查询 |
| 小于 | `EsCriteria.lt(fieldName, value)` | 范围查询 |
| 小于等于 | `EsCriteria.lte(fieldName, value)` | 范围查询 |
| 范围 | `EsCriteria.between(fieldName, fromValue, toValue)` | 范围查询 |
| 全文搜索 | `EsCriteria.match(fieldName, value)` | 全文搜索查询 |
| 全文搜索包含 | `EsCriteria.matchIn(fieldName, values)` | 全文搜索查询 |
| 全文搜索不包含 | `EsCriteria.matchNotIn(fieldName, values)` | 全文搜索查询 |
| 短语匹配 | `EsCriteria.matchPhraseEq(fieldName, value)` | 短语匹配查询 |
| 短语匹配包含 | `EsCriteria.matchPhraseIn(fieldName, values)` | 短语匹配查询 |
| 短语匹配不包含 | `EsCriteria.matchPhraseNotIn(fieldName, values)` | 短语匹配查询 |

### Text字段处理

对于Elasticsearch中的text字段：
- **精确查询**：手动添加`.keyword`后缀，如`"title.keyword"`
- **全文搜索**：直接使用字段名，如`"title"`
- **短语匹配**：直接使用字段名，如`"title"`

```java
// text字段的不同查询方式
EsQuery query = EsQuery.create()
    .must(EsCriteria.eq("title.keyword", "精确标题"))         // 精确匹配
    .must(EsCriteria.match("title", "全文搜索"))             // 全文搜索
    .must(EsCriteria.matchPhraseEq("title", "短语匹配"));     // 短语匹配
```

### 复杂查询示例

```java
// 复杂查询：包含AND和OR条件
EsQuery complexQuery = EsQuery.create()
    // AND条件
    .must(EsCriteria.gte("createTime", 1640995200000L))
    .must(EsCriteria.eq("status", 1))
    // OR条件组1
    .should("group1", EsCriteria.eq("agentEmail.keyword", "test@example.com"))
    .should("group1", EsCriteria.matchPhraseEq("groupName", "测试"))
    // OR条件组2
    .should("group2", EsCriteria.between("id", 100L, 200L))
    .should("group2", EsCriteria.in("type", Arrays.asList(1, 2, 3)))
    // 分页和排序
    .page(1, 20)
    .orderByDesc("createTime")
    .orderByAsc("id");

SearchSourceBuilder builder = EsQueryBuilder.build(complexQuery);
```

### 动态添加值

```java
// 支持动态添加值
EsCriteria criteria = EsCriteria.eq("status", 1)
    .addValue(2)  // 添加单个值
    .addValues(3, 4, 5);  // 批量添加值

EsQuery query = EsQuery.create().must(criteria);
```

### 分页和排序

```java
EsQuery query = EsQuery.create()
    .must(EsCriteria.eq("status", 1))
    .page(1, 20)  // 第1页，每页20条
    .orderByDesc("createTime")  // 按创建时间降序
    .orderByAsc("id");  // 按ID升序
```

### 高级用法

#### 独立构建查询条件

```java
// 构建独立的BoolQueryBuilder
EsQuery query = EsQuery.create()
    .must(EsCriteria.eq("status", "active"))
    .should("group1", EsCriteria.eq("type", "A"));

BoolQueryBuilder boolQuery = EsQueryBuilder.buildBoolQuery(query);

// 可以进一步添加其他条件
boolQuery.must(QueryBuilders.rangeQuery("createTime").gte("2023-01-01"));
```

#### 向现有查询添加条件

```java
// 向现有的BoolQueryBuilder添加条件
BoolQueryBuilder existingQuery = QueryBuilders.boolQuery()
    .must(QueryBuilders.termQuery("category", "electronics"));

EsQuery additionalQuery = EsQuery.create()
    .must(EsCriteria.eq("status", "active"))
    .should("group1", EsCriteria.gt("price", 100));

EsQueryBuilder.addConditions(additionalQuery, existingQuery);

// 最终构建SearchSourceBuilder
SearchSourceBuilder searchSource = new SearchSourceBuilder().query(existingQuery);
```

## API参考

### EsCriteria

主要的查询条件构建类，支持链式调用。

#### 构造方法
- `EsCriteria(String fieldName, EsOperationType operation)`

#### 静态工厂方法
- `eq(String fieldName, Object value)`: 等值查询
- `in(String fieldName, List<Object> values)`: IN查询
- `notIn(String fieldName, List<Object> values)`: NOT IN查询
- `gt(String fieldName, Object value)`: 大于查询
- `gte(String fieldName, Object value)`: 大于等于查询
- `lt(String fieldName, Object value)`: 小于查询
- `lte(String fieldName, Object value)`: 小于等于查询
- `between(String fieldName, Object fromValue, Object toValue)`: 范围查询
- `match(String fieldName, Object value)`: 全文搜索查询
- `matchIn(String fieldName, List<Object> values)`: 全文搜索包含查询
- `matchNotIn(String fieldName, List<Object> values)`: 全文搜索不包含查询
- `matchPhraseEq(String fieldName, Object value)`: 短语匹配查询
- `matchPhraseIn(String fieldName, List<Object> values)`: 短语匹配包含查询
- `matchPhraseNotIn(String fieldName, List<Object> values)`: 短语匹配不包含查询

#### 实例方法
- `addValue(Object value)`: 添加单个值
- `addValues(Object... values)`: 批量添加值
- `getFirstValue()`: 获取第一个值
- `getSecondValue()`: 获取第二个值

### EsQuery

查询对象，支持链式调用。

#### 方法
- `must(EsCriteria criteria)`: 添加AND条件
- `should(String groupKey, EsCriteria criteria)`: 添加OR条件
- `page(int pageNum, int pageSize)`: 设置分页
- `orderBy(String fieldName, String direction)`: 添加排序
- `orderByAsc(String fieldName)`: 升序排序
- `orderByDesc(String fieldName)`: 降序排序

### EsQueryBuilder

查询构建器，提供静态方法。

#### 方法
- `build(EsQuery esQuery)`: 构建完整的SearchSourceBuilder，包含查询条件、分页和排序
- `addConditions(EsQuery esQuery, BoolQueryBuilder boolQueryBuilder)`: 向现有的BoolQueryBuilder添加查询条件
- `buildBoolQuery(EsQuery esQuery)`: 构建并返回BoolQueryBuilder，仅包含查询条件
- `buildQueryConditions(EsQuery esQuery, BoolQueryBuilder boolQueryBuilder)`: 构建查询条件的核心逻辑（公共方法）

#### 使用场景
- **build()**: 适用于完整的查询场景，包含分页和排序
- **buildBoolQuery()**: 适用于只需要查询条件的场景，可以进一步自定义
- **addConditions()**: 适用于向现有查询添加条件的场景

## 最佳实践

### 1. 字段命名
- 直接使用ES中的字段名
- text字段精确查询时手动添加`.keyword`后缀
- 保持字段名与ES mapping一致

### 2. 查询优化
- 优先使用term查询（精确匹配）而非match查询
- 合理使用filter context提升性能
- 避免过深的嵌套查询
- 使用`buildBoolQuery()`方法可以更灵活地组合查询条件

### 3. 查询类型选择
- **精确匹配**：使用`eq`、`in`、`notIn`等操作
- **全文搜索**：使用`match`、`matchIn`、`matchNotIn`等操作，适合分词搜索
- **短语匹配**：使用`matchPhraseEq`、`matchPhraseIn`、`matchPhraseNotIn`等操作，保持词语顺序

### 4. 代码组织
- 将复杂查询条件封装为方法
- 使用常量定义常用字段名
- 保持查询逻辑的可读性
- 根据场景选择合适的构建方法：
  - 简单查询使用`build()`
  - 需要自定义的查询使用`buildBoolQuery()`
  - 组合查询使用`addConditions()`

### 5. 性能考虑
- 默认分页大小为20条，避免一次查询过多数据
- 默认按id字段升序排序，确保结果的一致性
- 使用filter context而非query context提升查询性能
