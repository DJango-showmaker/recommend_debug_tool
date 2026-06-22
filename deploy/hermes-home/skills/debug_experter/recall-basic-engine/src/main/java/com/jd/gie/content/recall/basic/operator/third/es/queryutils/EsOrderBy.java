package com.jd.gie.content.recall.basic.operator.third.es.queryutils;

import lombok.Getter;

/**
 * Elasticsearch查询排序条件
 *
 * <p>
 * 该类用于定义Elasticsearch查询的排序规则，支持按指定字段进行升序或降序排序。 可以与{@link EsQuery}配合使用，实现多字段排序功能。
 * </p>
 *
 * <h3>主要特性：</h3>
 * <ul>
 * <li>支持任意字段排序</li>
 * <li>支持升序（ASC）和降序（DESC）排序</li>
 * <li>支持多字段组合排序</li>
 * <li>提供链式调用支持</li>
 * </ul>
 *
 * <h3>使用示例：</h3> <pre>{@code
 * // 创建单个排序条件
 * EsOrderBy orderBy = new EsOrderBy("createTime", "DESC");
 *
 * // 在查询中使用排序
 * EsQuery query = new EsQuery()
 *     .must(EsCriteria.eq("status", "active"))
 *     .orderBy("createTime", "DESC")
 *     .orderBy("id", "ASC");
 *
 * // 多字段排序示例
 * List<EsOrderBy> orderByList = Arrays.asList(
 *     new EsOrderBy("priority", "DESC"),
 *     new EsOrderBy("createTime", "DESC"),
 *     new EsOrderBy("id", "ASC")
 * );
 * }</pre>
 *
 * <h3>排序方向说明：</h3>
 * <ul>
 * <li>"ASC" 或 "asc" - 升序排序</li>
 * <li>"DESC" 或 "desc" - 降序排序</li>
 * <li>其他值默认为升序</li>
 * </ul>
 *
 * @author ES查询构建工具
 * @version 1.0
 * @since 1.0
 */
@Getter
public class EsOrderBy {

    /**
     * 排序字段名 -- GETTER -- 获取排序字段名
     * @return 排序字段名
     *
     */
    private String field;

    /**
     * 排序方向（ASC/DESC） -- GETTER -- 获取排序方向
     * @return 排序方向（ASC/DESC）
     *
     */
    private String direction;

    /**
     * 默认构造函数
     *
     * <p>
     * 创建一个空的排序条件对象，需要后续设置字段名和排序方向。
     * </p>
     */
    public EsOrderBy() {
    }

    /**
     * 构造函数
     *
     * <p>
     * 创建一个完整的排序条件对象。
     * </p>
     *
     * <h4>使用示例：</h4> <pre>{@code
     * // 按创建时间降序排序
     * EsOrderBy orderBy = new EsOrderBy("createTime", "DESC");
     *
     * // 按ID升序排序
     * EsOrderBy orderBy = new EsOrderBy("id", "ASC");
     * }</pre>
     * @param field 排序字段名，不能为null或空字符串
     * @param direction 排序方向，"ASC"表示升序，"DESC"表示降序，不区分大小写
     */
    public EsOrderBy(String field, String direction) {
        this.field = field;
        this.direction = direction;
    }

    /**
     * 设置排序字段名
     *
     * <p>
     * 设置用于排序的Elasticsearch字段名。字段必须在索引中存在且支持排序。
     * </p>
     *
     * <h4>常用排序字段示例：</h4>
     * <ul>
     * <li>"id" - 文档ID</li>
     * <li>"createTime" - 创建时间</li>
     * <li>"updateTime" - 更新时间</li>
     * <li>"score" - 相关性评分</li>
     * <li>"priority" - 优先级</li>
     * </ul>
     * @param field 排序字段名，不能为null或空字符串
     */
    public void setField(String field) {
        this.field = field;
    }

    /**
     * 设置排序方向
     *
     * <p>
     * 设置字段的排序方向，支持升序和降序。
     * </p>
     *
     * <h4>支持的排序方向：</h4>
     * <ul>
     * <li>"ASC" 或 "asc" - 升序排序（从小到大）</li>
     * <li>"DESC" 或 "desc" - 降序排序（从大到小）</li>
     * <li>其他值 - 默认为升序</li>
     * </ul>
     * @param direction 排序方向，推荐使用"ASC"或"DESC"，不区分大小写
     */
    public void setDirection(String direction) {
        this.direction = direction;
    }

}