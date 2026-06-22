package com.jd.gie.content.recall.basic.operator.third.es.queryutils;

import lombok.Getter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Elasticsearch查询条件构建类
 *
 * 提供极简易用的API来构建ES查询条件，支持链式调用和动态添加值。
 *
 * 主要特性： - 支持所有常用的ES查询操作类型 - 支持动态添加查询值 - 链式调用，提升代码可读性
 *
 * 使用示例： <pre>
 * // 基本查询
 * EsCriteria criteria1 = EsCriteria.eq("status", 1);
 * EsCriteria criteria2 = EsCriteria.in("type", Arrays.asList(1, 2, 3));
 *
 * // 动态添加值
 * EsCriteria criteria3 = EsCriteria.eq("status", 1)
 *     .addValue(2)
 *     .addValues(3, 4, 5);
 *
 * // text字段处理
 * EsCriteria exactMatch = EsCriteria.eq("title.keyword", "精确标题");     // 精确匹配
 * EsCriteria matchQuery = EsCriteria.match("title", "全文搜索");          // 全文搜索
 * EsCriteria phraseMatch = EsCriteria.matchPhraseEq("title", "短语匹配"); // 短语匹配
 * </pre>
 *
 * @author ES查询工具
 * @version 2.0
 * @see EsOperationType
 * @see EsQuery
 */
@Getter
public class EsCriteria {

    /**
     * 查询字段名 对于text类型字段的精确查询，需要手动添加.keyword后缀 -- GETTER -- 获取查询字段名
     * @return String 字段名
     *
     */
    private String fieldName;

    /**
     * 查询操作类型 定义了具体的查询逻辑，如精确匹配、范围查询、模糊查询等 -- GETTER -- 获取查询操作类型
     * @return EsOperationType 操作类型
     *
     */
    private EsOperationType operation;

    /**
     * 查询值列表 支持单个值和多个值，根据操作类型的不同有不同的使用方式 -- GETTER -- 获取查询值列表
     * @return List<Object> 查询值列表
     *
     */
    private List<Object> values = new ArrayList<>();

    /**
     * 默认构造函数
     */
    public EsCriteria() {
    }

    /**
     * 构造函数
     * @param fieldName 查询字段名
     * @param operation 查询操作类型
     */
    public EsCriteria(String fieldName, EsOperationType operation) {
        this.fieldName = fieldName;
        this.operation = operation;
    }

    // ==================== 静态工厂方法 ====================

    /**
     * 创建精确匹配查询条件
     *
     * 使用term查询进行精确匹配，适用于keyword类型字段。 对于text类型字段，需要使用fieldName.keyword进行精确匹配。
     * @param fieldName 字段名
     * @param value 查询值
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.eq("status", 1)                    // 数值字段
     * EsCriteria.eq("name.keyword", "张三")         // text字段精确匹配
     * </pre>
     */
    public static EsCriteria eq(String fieldName, Object value) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.EQ);
        criteria.addValue(value);
        return criteria;
    }

    /**
     * 创建IN查询条件（包含）
     *
     * 查询字段值在指定列表中的文档，使用terms查询实现。
     * @param fieldName 字段名
     * @param values 查询值列表
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.in("status", Arrays.asList(1, 2, 3))
     * EsCriteria.in("category.keyword", Arrays.asList("电子", "服装"))
     * </pre>
     */
    public static EsCriteria in(String fieldName, List<Object> values) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.IN);
        criteria.setValues(values);
        return criteria;
    }

    /**
     * 创建NOT IN查询条件（不包含）
     *
     * 查询字段值不在指定列表中的文档，使用bool查询的mustNot子句实现。
     * @param fieldName 字段名
     * @param values 排除的值列表
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.notIn("status", Arrays.asList(0, -1))
     * EsCriteria.notIn("tag.keyword", Arrays.asList("已删除", "禁用"))
     * </pre>
     */
    public static EsCriteria notIn(String fieldName, List<Object> values) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.NOT_IN);
        criteria.setValues(values);
        return criteria;
    }

    /**
     * 创建大于查询条件
     *
     * 查询字段值大于指定值的文档，使用range查询实现。 适用于数值类型和日期类型字段。
     * @param fieldName 字段名
     * @param value 比较值
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.gt("price", 100.0)                    // 价格大于100
     * EsCriteria.gt("createTime", 1640995200000L)      // 创建时间大于指定时间戳
     * </pre>
     */
    public static EsCriteria gt(String fieldName, Object value) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.GT);
        criteria.addValue(value);
        return criteria;
    }

    /**
     * 创建大于等于查询条件
     *
     * 查询字段值大于等于指定值的文档，使用range查询实现。
     * @param fieldName 字段名
     * @param value 比较值
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.gte("score", 80)                     // 分数大于等于80
     * EsCriteria.gte("updateTime", 1640995200000L)    // 更新时间大于等于指定时间
     * </pre>
     */
    public static EsCriteria gte(String fieldName, Object value) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.GTE);
        criteria.addValue(value);
        return criteria;
    }

    /**
     * 创建小于查询条件
     *
     * 查询字段值小于指定值的文档，使用range查询实现。
     * @param fieldName 字段名
     * @param value 比较值
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.lt("age", 30)                        // 年龄小于30
     * EsCriteria.lt("endTime", System.currentTimeMillis()) // 结束时间小于当前时间
     * </pre>
     */
    public static EsCriteria lt(String fieldName, Object value) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.LT);
        criteria.addValue(value);
        return criteria;
    }

    /**
     * 创建小于等于查询条件
     *
     * 查询字段值小于等于指定值的文档，使用range查询实现。
     * @param fieldName 字段名
     * @param value 比较值
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.lte("quantity", 100)                 // 数量小于等于100
     * EsCriteria.lte("deadline", 1640995200000L)      // 截止时间小于等于指定时间
     * </pre>
     */
    public static EsCriteria lte(String fieldName, Object value) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.LTE);
        criteria.addValue(value);
        return criteria;
    }

    /**
     * 创建范围查询条件（闭区间）
     *
     * 查询字段值在指定范围内的文档，包含边界值。 使用range查询的gte和lte实现闭区间查询。
     * @param fieldName 字段名
     * @param fromValue 起始值（包含）
     * @param toValue 结束值（包含）
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.between("price", 50.0, 200.0)        // 价格在50到200之间
     * EsCriteria.between("createTime", startTime, endTime) // 创建时间在指定范围内
     * </pre>
     */
    public static EsCriteria between(String fieldName, Object fromValue, Object toValue) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.BETWEEN);
        criteria.addValue(fromValue);
        criteria.addValue(toValue);
        return criteria;
    }

    /**
     * 创建全文搜索查询条件
     *
     * 使用match查询进行全文搜索，会对查询文本进行分词分析。 适用于text类型字段的全文搜索，支持相关性评分。
     * @param fieldName 字段名
     * @param value 查询值
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.match("title", "Elasticsearch教程")    // 标题包含"Elasticsearch"或"教程"
     * EsCriteria.match("content", "Java开发")          // 内容包含"Java"或"开发"
     * </pre>
     */
    public static EsCriteria match(String fieldName, Object value) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.MATCH);
        criteria.addValue(value);
        return criteria;
    }

    /**
     * 创建全文搜索包含查询条件（OR关系）
     *
     * 查询字段值全文匹配列表中任意一个值的文档。 使用bool查询的should子句，实现OR逻辑。
     * @param fieldName 字段名
     * @param values 查询值列表
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.matchIn("title", Arrays.asList("Java", "Python", "Go"))
     * // 标题包含Java或Python或Go的文档
     * </pre>
     */
    public static EsCriteria matchIn(String fieldName, List<Object> values) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.MATCH_IN);
        criteria.setValues(values);
        return criteria;
    }

    /**
     * 创建全文搜索不包含查询条件（AND NOT关系）
     *
     * 查询字段值不全文匹配列表中任何一个值的文档。 使用bool查询的mustNot子句，排除匹配的文档。
     * @param fieldName 字段名
     * @param values 排除的值列表
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.matchNotIn("content", Arrays.asList("广告", "垃圾", "spam"))
     * // 内容不包含广告、垃圾、spam的文档
     * </pre>
     */
    public static EsCriteria matchNotIn(String fieldName, List<Object> values) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.MATCH_NOT_IN);
        criteria.setValues(values);
        return criteria;
    }

    /**
     * 创建短语匹配查询条件
     *
     * 使用match_phrase查询进行短语匹配，保持词语顺序。 适用于text类型字段的精确短语搜索，比match查询更精确。
     * @param fieldName 字段名
     * @param value 查询值
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.matchPhraseEq("title", "Elasticsearch教程")    // 标题包含"Elasticsearch教程"
     * EsCriteria.matchPhraseEq("content", "Java开发")          // 内容包含"Java开发"
     * </pre>
     */
    public static EsCriteria matchPhraseEq(String fieldName, Object value) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.MATCH_PHRASE_EQ);
        criteria.addValue(value);
        return criteria;
    }

    /**
     * 创建短语匹配包含查询条件（OR关系）
     *
     * 查询字段值短语匹配列表中任意一个值的文档。 使用bool查询的should子句，实现OR逻辑。
     * @param fieldName 字段名
     * @param values 查询值列表
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.matchPhraseIn("title", Arrays.asList("Java", "Python", "Go"))
     * // 标题包含Java或Python或Go的文档
     * </pre>
     */
    public static EsCriteria matchPhraseIn(String fieldName, List<Object> values) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.MATCH_PHRASE_IN);
        criteria.setValues(values);
        return criteria;
    }

    /**
     * 创建短语匹配不包含查询条件（AND NOT关系）
     *
     * 查询字段值不短语匹配列表中任何一个值的文档。 使用bool查询的mustNot子句，排除匹配的文档。
     * @param fieldName 字段名
     * @param values 排除的值列表
     * @return EsCriteria 查询条件对象
     *
     * 示例： <pre>
     * EsCriteria.matchPhraseNotIn("content", Arrays.asList("广告", "垃圾", "spam"))
     * // 内容不包含广告、垃圾、spam的文档
     * </pre>
     */
    public static EsCriteria matchPhraseNotIn(String fieldName, List<Object> values) {
        EsCriteria criteria = new EsCriteria(fieldName, EsOperationType.MATCH_PHRASE_NOT_IN);
        criteria.setValues(values);
        return criteria;
    }

    // ==================== 便捷方法 ====================

    /**
     * 添加单个查询值
     *
     * 支持链式调用，可以动态添加查询值。 常用于将单值查询转换为多值查询。
     * @param value 要添加的值
     * @return EsCriteria 当前对象，支持链式调用
     *
     * 示例： <pre>
     * EsCriteria criteria = EsCriteria.eq("status", 1)
     *     .addValue(2);  // 现在查询status为1或2的文档
     * </pre>
     */
    public EsCriteria addValue(Object value) {
        this.values.add(value);
        return this;
    }

    /**
     * 批量添加查询值
     *
     * 支持链式调用，可以一次性添加多个查询值。
     * @param values 要添加的值数组
     * @return EsCriteria 当前对象，支持链式调用
     *
     * 示例： <pre>
     * EsCriteria criteria = EsCriteria.eq("status", 1)
     *     .addValues(2, 3, 4);  // 现在查询status为1,2,3,4的文档
     * </pre>
     */
    public EsCriteria addValues(Object... values) {
        this.values.addAll(Arrays.asList(values));
        return this;
    }

    // ==================== Getters and Setters ====================

    /**
     * 设置查询字段名
     * @param fieldName 字段名
     */
    public void setFieldName(String fieldName) {
        this.fieldName = fieldName;
    }

    /**
     * 设置查询操作类型
     * @param operation 操作类型
     */
    public void setOperation(EsOperationType operation) {
        this.operation = operation;
    }

    /**
     * 设置查询值列表
     * @param values 查询值列表，如果为null则设置为空列表
     */
    public void setValues(List<Object> values) {
        this.values = values != null ? values : new ArrayList<>();
    }

    // ==================== 便捷获取方法 ====================

    /**
     * 获取第一个查询值
     *
     * 主要供EsOperationType使用，用于单值查询操作。
     * @return Object 第一个值，如果列表为空则返回null
     */
    public Object getFirstValue() {
        return values.isEmpty() ? null : values.get(0);
    }

    /**
     * 获取第二个查询值
     *
     * 主要供EsOperationType使用，用于范围查询等需要两个值的操作。
     * @return Object 第二个值，如果列表长度小于2则返回null
     */
    public Object getSecondValue() {
        return values.size() < 2 ? null : values.get(1);
    }

}