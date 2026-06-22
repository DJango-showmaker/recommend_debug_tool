package com.jd.gie.content.recall.basic.operator.third.es.queryutils;

import lombok.Getter;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;

/**
 * Elasticsearch查询操作类型枚举
 *
 * 提供常用的ES查询操作，支持精确匹配、范围查询、模糊查询等多种查询方式。 每个操作类型都会根据传入的查询条件构建对应的Elasticsearch QueryBuilder。
 *
 * 使用示例： <pre>
 * // 精确匹配
 * EsCriteria criteria = EsCriteria.eq("status", 1);
 * QueryBuilder query = criteria.getOperation().buildQuery(criteria);
 *
 * // 范围查询
 * EsCriteria rangeCriteria = EsCriteria.between("createTime", startTime, endTime);
 * QueryBuilder rangeQuery = rangeCriteria.getOperation().buildQuery(rangeCriteria);
 * </pre>
 *
 * @author ES查询工具
 * @version 2.0
 */
@Getter
public enum EsOperationType {

    /**
     * 精确匹配查询
     *
     * 使用term查询进行精确匹配，适用于keyword类型字段。 对于text类型字段，需要使用fieldName.keyword进行精确匹配。
     *
     * 示例： <pre>
     * EsCriteria.eq("status", 1)           // 数值字段
     * EsCriteria.eq("name.keyword", "张三") // text字段精确匹配
     * </pre>
     */
    EQ {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            return QueryBuilders.termQuery(criteria.getFieldName(), criteria.getFirstValue());
        }
    },

    /**
     * IN查询（包含）
     *
     * 查询字段值在指定列表中的文档，使用terms查询实现。
     *
     * 示例： <pre>
     * EsCriteria.in("status", Arrays.asList(1, 2, 3))
     * EsCriteria.in("category.keyword", Arrays.asList("电子", "服装"))
     * </pre>
     */
    IN {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            return QueryBuilders.termsQuery(criteria.getFieldName(), criteria.getValues());
        }
    },

    /**
     * NOT IN查询（不包含）
     *
     * 查询字段值不在指定列表中的文档，使用bool查询的mustNot子句实现。
     *
     * 示例： <pre>
     * EsCriteria.notIn("status", Arrays.asList(0, -1))
     * EsCriteria.notIn("tag.keyword", Arrays.asList("已删除", "禁用"))
     * </pre>
     */
    NOT_IN {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();
            return boolQuery.mustNot(QueryBuilders.termsQuery(criteria.getFieldName(), criteria.getValues()));
        }
    },

    /**
     * 大于查询
     *
     * 查询字段值大于指定值的文档，使用range查询实现。 适用于数值类型和日期类型字段。
     *
     * 示例： <pre>
     * EsCriteria.gt("price", 100.0)                    // 价格大于100
     * EsCriteria.gt("createTime", 1640995200000L)      // 创建时间大于指定时间戳
     * </pre>
     */
    GT {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            return QueryBuilders.rangeQuery(criteria.getFieldName()).gt(criteria.getFirstValue());
        }
    },

    /**
     * 大于等于查询
     *
     * 查询字段值大于等于指定值的文档，使用range查询实现。
     *
     * 示例： <pre>
     * EsCriteria.gte("score", 80)                     // 分数大于等于80
     * EsCriteria.gte("updateTime", 1640995200000L)    // 更新时间大于等于指定时间
     * </pre>
     */
    GTE {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            return QueryBuilders.rangeQuery(criteria.getFieldName()).gte(criteria.getFirstValue());
        }
    },

    /**
     * 小于查询
     *
     * 查询字段值小于指定值的文档，使用range查询实现。
     *
     * 示例： <pre>
     * EsCriteria.lt("age", 30)                        // 年龄小于30
     * EsCriteria.lt("endTime", System.currentTimeMillis()) // 结束时间小于当前时间
     * </pre>
     */
    LT {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            return QueryBuilders.rangeQuery(criteria.getFieldName()).lt(criteria.getFirstValue());
        }
    },

    /**
     * 小于等于查询
     *
     * 查询字段值小于等于指定值的文档，使用range查询实现。
     *
     * 示例： <pre>
     * EsCriteria.lte("quantity", 100)                 // 数量小于等于100
     * EsCriteria.lte("deadline", 1640995200000L)      // 截止时间小于等于指定时间
     * </pre>
     */
    LTE {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            return QueryBuilders.rangeQuery(criteria.getFieldName()).lte(criteria.getFirstValue());
        }
    },

    /**
     * 范围查询（闭区间）
     *
     * 查询字段值在指定范围内的文档，包含边界值。 使用range查询的gte和lte实现闭区间查询。
     *
     * 示例： <pre>
     * EsCriteria.between("price", 50.0, 200.0)        // 价格在50到200之间
     * EsCriteria.between("createTime", startTime, endTime) // 创建时间在指定范围内
     * </pre>
     */
    BETWEEN {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            return QueryBuilders.rangeQuery(criteria.getFieldName())
                .gte(criteria.getFirstValue())
                .lte(criteria.getSecondValue());
        }
    },

    /**
     * 全文搜索查询
     *
     * 使用match查询进行全文搜索，会对查询文本进行分词分析。 适用于text类型字段的全文搜索，支持相关性评分。
     *
     * 示例： <pre>
     * EsCriteria.match("title", "Elasticsearch教程")    // 标题包含"Elasticsearch"或"教程"
     * EsCriteria.match("content", "Java开发")          // 内容包含"Java"或"开发"
     * </pre>
     */
    MATCH {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            return QueryBuilders.matchQuery(criteria.getFieldName(), criteria.getFirstValue());
        }
    },

    /**
     * 全文搜索包含查询（OR关系）
     *
     * 查询字段值全文匹配列表中任意一个值的文档。 使用bool查询的should子句，实现OR逻辑。
     *
     * 示例： <pre>
     * EsCriteria.matchIn("title", Arrays.asList("Java", "Python", "Go"))
     * // 标题包含Java或Python或Go的文档
     * </pre>
     */
    MATCH_IN {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();
            for (Object value : criteria.getValues()) {
                boolQuery.should(QueryBuilders.matchQuery(criteria.getFieldName(), value));
            }
            // 设置至少匹配一个条件
            boolQuery.minimumShouldMatch(1);
            return boolQuery;
        }
    },

    /**
     * 全文搜索不包含查询（AND NOT关系）
     *
     * 查询字段值不全文匹配列表中任何一个值的文档。 使用bool查询的mustNot子句，排除匹配的文档。
     *
     * 示例： <pre>
     * EsCriteria.matchNotIn("content", Arrays.asList("广告", "垃圾", "spam"))
     * // 内容不包含广告、垃圾、spam的文档
     * </pre>
     */
    MATCH_NOT_IN {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();
            for (Object value : criteria.getValues()) {
                boolQuery.mustNot(QueryBuilders.matchQuery(criteria.getFieldName(), value));
            }
            return boolQuery;
        }
    },

    /**
     * 短语匹配查询
     *
     * 使用match_phrase查询进行短语匹配，保持词语顺序。 适用于text类型字段的精确短语搜索，比match查询更精确。
     *
     * 示例： <pre>
     * EsCriteria.matchPhraseEq("title", "Elasticsearch教程")    // 标题包含"Elasticsearch教程"
     * EsCriteria.matchPhraseEq("content", "Java开发")          // 内容包含"Java开发"
     * </pre>
     */
    MATCH_PHRASE_EQ {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            return QueryBuilders.matchPhraseQuery(criteria.getFieldName(), criteria.getFirstValue());
        }
    },

    /**
     * 短语匹配包含查询（OR关系）
     *
     * 查询字段值短语匹配列表中任意一个值的文档。 使用bool查询的should子句，实现OR逻辑。
     *
     * 示例： <pre>
     * EsCriteria.matchPhraseIn("title", Arrays.asList("Java", "Python", "Go"))
     * // 标题包含Java或Python或Go的文档
     * </pre>
     */
    MATCH_PHRASE_IN {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();
            for (Object value : criteria.getValues()) {
                boolQuery.should(QueryBuilders.matchPhraseQuery(criteria.getFieldName(), value));
            }
            // 设置至少匹配一个条件
            boolQuery.minimumShouldMatch(1);
            return boolQuery;
        }
    },

    /**
     * 短语匹配不包含查询（AND NOT关系）
     *
     * 查询字段值不短语匹配列表中任何一个值的文档。 使用bool查询的mustNot子句，排除匹配的文档。
     *
     * 示例： <pre>
     * EsCriteria.matchPhraseNotIn("content", Arrays.asList("广告", "垃圾", "spam"))
     * // 内容不包含广告、垃圾、spam的文档
     * </pre>
     */
    MATCH_PHRASE_NOT_IN {
        @Override
        public QueryBuilder buildQuery(EsCriteria criteria) {
            BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();
            for (Object value : criteria.getValues()) {
                boolQuery.mustNot(QueryBuilders.matchPhraseQuery(criteria.getFieldName(), value));
            }
            return boolQuery;
        }
    };

    /**
     * 构建Elasticsearch查询条件
     *
     * 根据查询条件构建对应的QueryBuilder对象，用于Elasticsearch查询。
     * @param criteria 查询条件，包含字段名、操作类型和查询值
     * @return QueryBuilder ES查询构建器
     * @throws IllegalArgumentException 当查询条件不合法时抛出
     */
    public abstract QueryBuilder buildQuery(EsCriteria criteria);

}