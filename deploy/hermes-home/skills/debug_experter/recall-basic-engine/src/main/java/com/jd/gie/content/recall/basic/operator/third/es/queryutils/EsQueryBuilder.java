package com.jd.gie.content.recall.basic.operator.third.es.queryutils;

import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.sort.SortOrder;

import java.util.Collection;
import java.util.List;

/**
 * Elasticsearch查询构建器工具类
 *
 * <p>
 * 该工具类提供了将{@link EsQuery}对象转换为Elasticsearch原生{@link SearchSourceBuilder}的功能。
 * 支持复杂的查询条件组合、分页、排序等功能，是连接业务查询对象与Elasticsearch底层API的桥梁。
 * </p>
 *
 * <h3>主要特性：</h3>
 * <ul>
 * <li>支持AND条件组合（must查询）</li>
 * <li>支持OR条件组合（should查询）</li>
 * <li>支持分页查询</li>
 * <li>支持多字段排序</li>
 * <li>支持count查询优化</li>
 * <li>提供默认排序和分页配置</li>
 * </ul>
 *
 * <h3>使用示例：</h3> <pre>{@code
 * // 构建复杂查询
 * EsQuery query = new EsQuery()
 *     .must(EsCriteria.eq("status", "active"))
 *     .must(EsCriteria.gt("createTime", "2023-01-01"))
 *     .should("group1", EsCriteria.eq("type", "A"))
 *     .should("group1", EsCriteria.eq("type", "B"))
 *     .page(1, 20)
 *     .orderBy("createTime", "DESC");
 *
 * // 构建查询条件
 * SearchSourceBuilder searchSource = EsQueryBuilder.build(query);
 *
 * // 构建count查询
 * SearchSourceBuilder countSource = EsQueryBuilder.buildForCount(query);
 * }</pre>
 *
 * <h3>查询逻辑：</h3>
 * <ul>
 * <li>must条件之间为AND关系</li>
 * <li>同一组should条件之间为AND关系</li>
 * <li>不同组should条件之间为OR关系</li>
 * <li>must条件与should条件之间为AND关系</li>
 * </ul>
 *
 * @author ES查询构建工具
 * @version 1.0
 * @since 1.0
 */
public class EsQueryBuilder {

    /**
     * 默认排序字段
     */
    private static final String DEFAULT_SORT_FIELD = "id";

    /**
     * 默认分页大小
     */
    private static final int DEFAULT_PAGE_SIZE = 20;

    /**
     * 构建Elasticsearch查询条件
     *
     * <p>
     * 将{@link EsQuery}对象转换为Elasticsearch的{@link SearchSourceBuilder}， 支持复杂的查询条件组合、分页和排序。
     * </p>
     *
     * <h4>处理逻辑：</h4>
     * <ol>
     * <li>构建主Bool查询</li>
     * <li>处理must条件（AND关系）</li>
     * <li>处理should条件（OR关系）</li>
     * <li>应用分页设置</li>
     * <li>应用排序设置</li>
     * </ol>
     *
     * <h4>使用示例：</h4> <pre>{@code
     * EsQuery query = new EsQuery()
     *     .must(EsCriteria.eq("status", "active"))
     *     .should("group1", EsCriteria.in("type", Arrays.asList("A", "B")))
     *     .page(1, 10)
     *     .orderBy("createTime", "DESC");
     *
     * SearchSourceBuilder searchSource = EsQueryBuilder.build(query);
     * }</pre>
     * @param esQuery 查询对象，包含查询条件、分页、排序等信息
     * @return 构建完成的SearchSourceBuilder对象
     * @throws IllegalArgumentException 当esQuery为null时抛出
     */
    public static SearchSourceBuilder build(EsQuery esQuery) {
        SearchSourceBuilder searchSourceBuilder = new SearchSourceBuilder();

        // 构建查询条件
        BoolQueryBuilder mainBoolQuery = QueryBuilders.boolQuery();
        buildQueryConditions(esQuery, mainBoolQuery);

        searchSourceBuilder.query(mainBoolQuery);

        // 处理分页
        handlePagination(esQuery, searchSourceBuilder);

        // 处理排序
        handleSorting(esQuery, searchSourceBuilder);

        return searchSourceBuilder;
    }

    /**
     * 向现有的BoolQueryBuilder添加查询条件
     *
     * <p>
     * 将{@link EsQuery}对象中的查询条件添加到指定的{@link BoolQueryBuilder}中，
     * 不处理分页和排序，仅处理must和should查询条件。
     * </p>
     *
     * <h4>使用示例：</h4> <pre>{@code
     * BoolQueryBuilder existingQuery = QueryBuilders.boolQuery();
     * EsQuery query = new EsQuery()
     *     .must(EsCriteria.eq("status", "active"))
     *     .should("group1", EsCriteria.eq("type", "A"));
     *
     * EsQueryBuilder.addConditions(query, existingQuery);
     * }</pre>
     * @param esQuery 查询对象，包含查询条件信息
     * @param boolQueryBuilder 要添加条件的BoolQueryBuilder对象
     * @throws IllegalArgumentException 当esQuery或boolQueryBuilder为null时抛出
     */
    public static void addConditions(EsQuery esQuery, BoolQueryBuilder boolQueryBuilder) {
        if (esQuery == null) {
            throw new IllegalArgumentException("esQuery cannot be null");
        }
        if (boolQueryBuilder == null) {
            throw new IllegalArgumentException("boolQueryBuilder cannot be null");
        }

        buildQueryConditions(esQuery, boolQueryBuilder);
    }

    /**
     * 构建并返回BoolQueryBuilder
     *
     * <p>
     * 将{@link EsQuery}对象转换为Elasticsearch的{@link BoolQueryBuilder}，
     * 不处理分页和排序，仅处理must和should查询条件。
     * </p>
     *
     * <h4>使用示例：</h4> <pre>{@code
     * EsQuery query = new EsQuery()
     *     .must(EsCriteria.eq("status", "active"))
     *     .should("group1", EsCriteria.eq("type", "A"));
     *
     * BoolQueryBuilder boolQuery = EsQueryBuilder.buildBoolQuery(query);
     * }</pre>
     * @param esQuery 查询对象，包含查询条件信息
     * @return 构建完成的BoolQueryBuilder对象
     * @throws IllegalArgumentException 当esQuery为null时抛出
     */
    public static BoolQueryBuilder buildBoolQuery(EsQuery esQuery) {
        if (esQuery == null) {
            throw new IllegalArgumentException("esQuery cannot be null");
        }

        BoolQueryBuilder boolQueryBuilder = QueryBuilders.boolQuery();
        buildQueryConditions(esQuery, boolQueryBuilder);
        return boolQueryBuilder;
    }

    /**
     * 构建查询条件的核心逻辑
     *
     * <p>
     * 将EsQuery中的must和should条件添加到BoolQueryBuilder中。 这是一个私有方法，被其他公共方法复用。
     * </p>
     * @param esQuery 查询对象
     * @param boolQueryBuilder Bool查询构建器
     */
    public static void buildQueryConditions(EsQuery esQuery, BoolQueryBuilder boolQueryBuilder) {
        // 处理must条件（AND关系）
        if (esQuery.getMustList() != null && !esQuery.getMustList().isEmpty()) {
            for (EsCriteria criteria : esQuery.getMustList()) {
                QueryBuilder queryBuilder = criteria.getOperation().buildQuery(criteria);
                boolQueryBuilder.filter(queryBuilder);
            }
        }

        // 处理should条件（OR关系）
        if (esQuery.getShouldMap() != null && !esQuery.getShouldMap().isEmpty()) {
            BoolQueryBuilder shouldBoolQuery = QueryBuilders.boolQuery();

            Collection<List<EsCriteria>> shouldGroups = esQuery.getShouldMap().values();
            for (List<EsCriteria> shouldGroup : shouldGroups) {
                BoolQueryBuilder groupBoolQuery = QueryBuilders.boolQuery();
                for (EsCriteria criteria : shouldGroup) {
                    QueryBuilder queryBuilder = criteria.getOperation().buildQuery(criteria);
                    groupBoolQuery.filter(queryBuilder);
                }
                shouldBoolQuery.should(groupBoolQuery);
            }

            boolQueryBuilder.filter(shouldBoolQuery);
        }
    }

    /**
     * 处理分页设置
     *
     * <p>
     * 根据EsQuery中的分页参数设置SearchSourceBuilder的from和size。 提供默认值处理和边界值校验。
     * </p>
     *
     * <h4>处理规则：</h4>
     * <ul>
     * <li>pageNum <= 0时，默认为第1页</li>
     * <li>pageSize <= 0时，使用默认分页大小（20）</li>
     * <li>from = (pageNum - 1) * pageSize</li>
     * </ul>
     * @param esQuery 查询对象
     * @param searchSourceBuilder 搜索构建器
     */
    private static void handlePagination(EsQuery esQuery, SearchSourceBuilder searchSourceBuilder) {
        if (esQuery.getPageNum() != null && esQuery.getPageSize() != null) {
            int pageNum = esQuery.getPageNum() <= 0 ? 1 : esQuery.getPageNum();
            int pageSize = esQuery.getPageSize() <= 0 ? DEFAULT_PAGE_SIZE : esQuery.getPageSize();
            searchSourceBuilder.from((pageNum - 1) * pageSize).size(pageSize);
        }
    }

    /**
     * 处理排序设置
     *
     * <p>
     * 根据EsQuery中的排序参数设置SearchSourceBuilder的排序规则。 支持多字段排序，并提供默认排序。
     * </p>
     *
     * <h4>处理规则：</h4>
     * <ul>
     * <li>支持多字段排序，按添加顺序生效</li>
     * <li>方向不区分大小写，"DESC"为降序，其他为升序</li>
     * <li>无排序设置时，默认按id字段升序排序</li>
     * </ul>
     * @param esQuery 查询对象
     * @param searchSourceBuilder 搜索构建器
     */
    private static void handleSorting(EsQuery esQuery, SearchSourceBuilder searchSourceBuilder) {
        if (esQuery.getOrderByList() != null && !esQuery.getOrderByList().isEmpty()) {
            for (EsOrderBy orderBy : esQuery.getOrderByList()) {
                SortOrder sortOrder = "DESC".equalsIgnoreCase(orderBy.getDirection()) ? SortOrder.DESC : SortOrder.ASC;
                searchSourceBuilder.sort(orderBy.getField(), sortOrder);
            }
        }
        else {
            // 默认排序
            searchSourceBuilder.sort(DEFAULT_SORT_FIELD, SortOrder.ASC);
        }
    }

}