package com.jd.gie.content.recall.basic.operator.third.es.queryutils;

import org.elasticsearch.search.builder.SearchSourceBuilder;

import java.util.Arrays;

/**
 * Elasticsearch查询构建器使用示例
 *
 * <p>
 * 该示例类展示了ES查询构建工具的各种使用场景和最佳实践。
 * 通过具体的代码示例，演示如何使用{@link EsQuery}、{@link EsCriteria}和{@link EsQueryBuilder}
 * 构建简单查询、复杂查询、分页查询、排序查询以及count查询等。
 * </p>
 *
 * <h3>示例覆盖场景：</h3>
 * <ul>
 * <li>简单条件查询（等值、范围、包含）</li>
 * <li>复杂OR条件组合查询</li>
 * <li>分页和排序查询</li>
 * <li>count统计查询</li>
 * <li>动态添加查询值</li>
 * <li>text字段的精确和模糊查询</li>
 * </ul>
 *
 * <h3>使用建议：</h3>
 * <ul>
 * <li>text字段精确查询需要使用.keyword后缀</li>
 * <li>text字段模糊查询直接使用字段名</li>
 * <li>数值和日期字段可以直接使用</li>
 * <li>OR条件需要使用分组方式组织</li>
 * </ul>
 *
 * <h3>运行方式：</h3> <pre>{@code
 * // 直接运行main方法查看输出
 * java EsQueryBuilderExample
 * }</pre>
 *
 * @author ES查询构建工具
 * @version 1.0
 * @since 1.0
 */
public class EsQueryBuilderExample {

    /**
     * 主方法 - 演示各种查询场景
     *
     * <p>
     * 通过多个示例展示ES查询构建工具的使用方法， 每个示例都会输出对应的Elasticsearch查询JSON， 便于理解和调试查询逻辑。
     * </p>
     * @param args 命令行参数（未使用）
     */
    public static void main(String[] args) {

        // 示例1：简单查询 - 基础API使用
        System.out.println("=== 示例1：简单查询 ===");
        EsQuery query1 = EsQuery.create()
            .must(EsCriteria.eq("id", 123L)) // 等值查询
            .must(EsCriteria.in("groupName.keyword", Arrays.asList("group1", "group2"))) // 包含查询
            .page(1, 20) // 分页设置
            .orderByDesc("createTime"); // 降序排序

        SearchSourceBuilder builder1 = EsQueryBuilder.build(query1);
        System.out.println("Query 1: " + builder1);
        System.out.println();

        // 示例2：复杂查询（包含OR条件）
        System.out.println("=== 示例2：复杂OR条件查询 ===");
        EsQuery query2 = EsQuery.create()
            .must(EsCriteria.gte("createTime", 1640995200000L)) // 大于等于条件
            .should("group1", EsCriteria.eq("agentEmail.keyword", "test@example.com")) // OR组1：精确匹配
            .should("group1", EsCriteria.matchPhraseEq("groupName", "测试")) // OR组1：模糊匹配
            .should("group2", EsCriteria.between("id", 100L, 200L)) // OR组2：范围查询
            .page(2, 10); // 第2页，每页10条

        SearchSourceBuilder builder2 = EsQueryBuilder.build(query2);
        System.out.println("Query 2: " + builder2);
        System.out.println();

        // 示例3：动态添加值的便捷用法
        System.out.println("=== 示例4：动态添加查询值 ===");
        EsQuery query3 = EsQuery.create()
            .must(EsCriteria.eq("status", 1)
                .addValue(2) // 动态添加单个值
                .addValues(3, 4, 5)) // 批量添加多个值
            .orderByAsc("id"); // 升序排序

        System.out.println("Query 3: " + EsQueryBuilder.build(query3));
        System.out.println();

        // 示例5：text字段的精确和模糊查询
        System.out.println("=== 示例5：text字段查询技巧 ===");
        EsQuery query4 = EsQuery.create()
            .must(EsCriteria.eq("title.keyword", "精确标题")) // text字段精确查询（使用.keyword）
            .must(EsCriteria.matchPhraseEq("content", "模糊内容")); // text字段模糊查询（直接使用字段名）

        System.out.println("Query 4: " + EsQueryBuilder.build(query4));
        System.out.println();

        System.out.println("=== 所有示例执行完成 ===");
    }

}