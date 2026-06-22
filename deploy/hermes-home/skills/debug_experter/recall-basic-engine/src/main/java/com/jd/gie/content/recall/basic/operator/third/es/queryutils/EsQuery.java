package com.jd.gie.content.recall.basic.operator.third.es.queryutils;

import lombok.Getter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Elasticsearch查询对象
 *
 * 用于构建复杂的ES查询，支持AND条件、OR条件组合、分页和排序。 提供流畅的链式调用API，让查询构建更加直观和易读。
 *
 * 主要功能： - 支持must条件（AND关系） - 支持should条件分组（OR关系） - 支持分页设置 - 支持多字段排序 - 链式调用，代码简洁
 *
 * 使用示例： <pre>
 * // 基本查询
 * EsQuery query = EsQuery.create()
 *     .must(EsCriteria.eq("status", 1))
 *     .must(EsCriteria.gte("createTime", startTime))
 *     .page(1, 20)
 *     .orderByDesc("createTime");
 *
 * // 复杂查询（包含OR条件）
 * EsQuery complexQuery = EsQuery.create()
 *     .must(EsCriteria.eq("status", 1))                    // AND条件
 *     .should("group1", EsCriteria.eq("type", "A"))        // OR条件组1
 *     .should("group1", EsCriteria.eq("type", "B"))        // OR条件组1
 *     .should("group2", EsCriteria.gt("score", 80))        // OR条件组2
 *     .should("group2", EsCriteria.in("tag", tags))        // OR条件组2
 *     .page(1, 10)
 *     .orderByDesc("score")
 *     .orderByAsc("id");
 * </pre>
 *
 * @author ES查询工具
 * @version 2.0
 * @see EsCriteria
 * @see EsQueryBuilder
 * @see EsOrderBy
 */
@Getter
public class EsQuery {

    /**
     * must条件列表（AND关系） 所有条件都必须满足 -- GETTER -- 获取must条件列表
     * @return List<EsCriteria> must条件列表
     *
     */
    private List<EsCriteria> mustList = new ArrayList<>();

    /**
     * should条件分组映射（OR关系） key为分组名，value为该分组内的条件列表 同一分组内的条件为AND关系，不同分组间为OR关系 -- GETTER --
     * 获取should条件分组映射
     * @return Map<String, List<EsCriteria>> should条件分组映射
     *
     */
    private Map<String, List<EsCriteria>> shouldMap = new HashMap<>();

    /**
     * 页码（从1开始） -- GETTER -- 获取页码
     * @return Integer 页码，从1开始
     *
     */
    private Integer pageNum;

    /**
     * 每页大小 -- GETTER -- 获取每页大小
     * @return Integer 每页大小
     *
     */
    private Integer pageSize;

    /**
     * 排序条件列表 按添加顺序进行多字段排序 -- GETTER -- 获取排序条件列表
     * @return List<EsOrderBy> 排序条件列表
     *
     */
    private List<EsOrderBy> orderByList = new ArrayList<>();

    /**
     * 默认构造函数
     */
    public EsQuery() {
    }

    /**
     * 创建查询对象的静态工厂方法
     * @return EsQuery 新的查询对象
     *
     * 示例： <pre>
     * EsQuery query = EsQuery.create();
     * </pre>
     */
    public static EsQuery create() {
        return new EsQuery();
    }

    // ==================== 查询条件方法 ====================

    /**
     * 添加must条件（AND关系）
     *
     * 所有must条件都必须同时满足。
     * @param criteria 查询条件
     * @return EsQuery 当前对象，支持链式调用
     *
     * 示例： <pre>
     * query.must(EsCriteria.eq("status", 1))
     *      .must(EsCriteria.gte("createTime", startTime));
     * </pre>
     */
    public EsQuery must(EsCriteria criteria) {
        this.mustList.add(criteria);
        return this;
    }

    /**
     * 添加should条件（OR关系）
     *
     * 同一groupKey下的条件为AND关系，不同groupKey间为OR关系。 这样可以实现复杂的逻辑组合：(A AND B) OR (C AND D)
     * @param groupKey 分组键，用于标识OR条件组
     * @param criteria 查询条件
     * @return EsQuery 当前对象，支持链式调用
     *
     * 示例： <pre>
     * query.should("group1", EsCriteria.eq("type", "A"))
     *      .should("group1", EsCriteria.gt("score", 80))     // group1: type=A AND score>80
     *      .should("group2", EsCriteria.eq("status", 1));    // group2: status=1
     * // 最终逻辑：(type=A AND score>80) OR (status=1)
     * </pre>
     */
    public EsQuery should(String groupKey, EsCriteria criteria) {
        this.shouldMap.computeIfAbsent(groupKey, k -> new ArrayList<>()).add(criteria);
        return this;
    }

    // ==================== 分页方法 ====================

    /**
     * 设置分页参数
     * @param pageNum 页码，从1开始
     * @param pageSize 每页大小
     * @return EsQuery 当前对象，支持链式调用
     *
     * 示例： <pre>
     * query.page(1, 20);  // 第1页，每页20条
     * </pre>
     */
    public EsQuery page(int pageNum, int pageSize) {
        this.pageNum = pageNum;
        this.pageSize = pageSize;
        return this;
    }

    // ==================== 排序方法 ====================

    /**
     * 添加排序条件
     * @param fieldName 排序字段名
     * @param direction 排序方向，"ASC"或"DESC"
     * @return EsQuery 当前对象，支持链式调用
     *
     * 示例： <pre>
     * query.orderBy("createTime", "DESC")
     *      .orderBy("id", "ASC");
     * </pre>
     */
    public EsQuery orderBy(String fieldName, String direction) {
        this.orderByList.add(new EsOrderBy(fieldName, direction));
        return this;
    }

    /**
     * 添加升序排序条件
     * @param fieldName 排序字段名
     * @return EsQuery 当前对象，支持链式调用
     *
     * 示例： <pre>
     * query.orderByAsc("id");
     * </pre>
     */
    public EsQuery orderByAsc(String fieldName) {
        return orderBy(fieldName, "ASC");
    }

    /**
     * 添加降序排序条件
     * @param fieldName 排序字段名
     * @return EsQuery 当前对象，支持链式调用
     *
     * 示例： <pre>
     * query.orderByDesc("createTime");
     * </pre>
     */
    public EsQuery orderByDesc(String fieldName) {
        return orderBy(fieldName, "DESC");
    }

    // ==================== Getters and Setters ====================

    /**
     * 设置must条件列表
     * @param mustList must条件列表
     */
    public void setMustList(List<EsCriteria> mustList) {
        this.mustList = mustList;
    }

    /**
     * 设置should条件分组映射
     * @param shouldMap should条件分组映射
     */
    public void setShouldMap(Map<String, List<EsCriteria>> shouldMap) {
        this.shouldMap = shouldMap;
    }

    /**
     * 设置页码
     * @param pageNum 页码，从1开始
     */
    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum;
    }

    /**
     * 设置每页大小
     * @param pageSize 每页大小
     */
    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    /**
     * 设置排序条件列表
     * @param orderByList 排序条件列表
     */
    public void setOrderByList(List<EsOrderBy> orderByList) {
        this.orderByList = orderByList;
    }

}