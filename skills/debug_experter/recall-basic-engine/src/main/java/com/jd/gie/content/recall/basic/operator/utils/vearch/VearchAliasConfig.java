package com.jd.gie.content.recall.basic.operator.utils.vearch;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Vearch 别名管理配置
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VearchAliasConfig {

    /**
     * 是否启用别名管理
     */
    private boolean enabled = false;

    /**
     * 别名切换策略配置
     */
    private AliasSwitchStrategy switchStrategy;

    /**
     * 别名清理配置
     */
    private AliasCleanupConfig cleanupConfig;

    /**
     * Space 命名配置
     */
    private SpaceNamingConfig namingConfig;

    /**
     * 别名切换策略
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AliasSwitchStrategy {

        private boolean enabled = false;

        /**
         * 切换策略类型
         */
        private SwitchType type = SwitchType.CRON;

        /**
         * 切换策略类型枚举
         */
        public enum SwitchType {

            /**
             * 基于 Cron 表达式的定时切换
             */
            CRON,

            ;

        }

    }

    /**
     * 别名清理配置
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AliasCleanupConfig {

        /**
         * 是否启用自动清理
         */
        private boolean enabled = true;

        /**
         * 保留的别名个数 超过此数量的旧别名将被自动删除 默认保留 7 个
         */
        private int retainCount = 7;

        /**
         * 保留的天数（对于 BY_TIME 和 HYBRID 策略） 超过此天数的 space 将被自动删除 例如：retainDays=7 表示保留7天内的
         * space
         */
        private Integer retainDays;

        /**
         * 清理策略
         */
        private CleanupStrategy strategy = CleanupStrategy.BY_COUNT;

        /**
         * 清理策略枚举
         */
        public enum CleanupStrategy {

            /**
             * 按数量保留（保留最新的 N 个） 例如：retainCount=7 表示保留最新7个 space，删除第8个及之后的
             */
            BY_COUNT,;

        }

    }

    /**
     * Space 命名配置
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SpaceNamingConfig {

        /**
         * Space 名称生成策略
         */
        private NamingStrategy strategy = NamingStrategy.DAY;

        /**
         * Space 前缀 用于生成新 Space 名称
         */
        private String prefix;

        /**
         * 时间戳格式 默认：yyyyMMdd 支持：yyyyMMddHHmmss、yyyyMMddHH 等
         */
        private String timestampPattern = "yyyyMMdd";

        /**
         * 分隔符 默认：下划线
         */
        private String separator = "_";

        /**
         * Space 名称生成策略枚举
         */
        public enum NamingStrategy {

            /**
             * 基于天（按日期）生成 格式：{prefix}_{yyyyMMdd} 例如：live_cover_emb_20260105
             */
            DAY {
                @Override
                public String generate(NamingContext context, String prefix, String separator) {
                    // 获取时间戳，如果没有则使用当前时间
                    long timestamp = context.getTimestamp() != null ? context.getTimestamp()
                            : System.currentTimeMillis();

                    // 转换为 LocalDateTime
                    LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp),
                            ZoneId.systemDefault());

                    // 应用偏移量（天数）
                    if (context.getOffset() != null) {
                        dateTime = dateTime.plusDays(context.getOffset());
                    }

                    // 格式化为 yyyyMMdd
                    DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd");
                    String dateStr = dateTime.format(formatter);

                    return buildSpaceName(prefix, dateStr, separator);
                }
            };

            /**
             * 生成 Space 名称
             * @param context 命名上下文参数
             * @param prefix Space 前缀
             * @param separator 分隔符
             * @return 生成的 Space 名称
             */
            public abstract String generate(NamingContext context, String prefix, String separator);

            /**
             * 构建 Space 名称的通用方法
             */
            protected static String buildSpaceName(String prefix, String middlePart, String separator) {
                StringBuilder sb = new StringBuilder();

                // 添加前缀
                if (prefix != null && !prefix.isEmpty()) {
                    sb.append(prefix);
                }

                // 添加中间部分
                if (middlePart != null && !middlePart.isEmpty()) {
                    if (sb.length() > 0) {
                        sb.append(separator);
                    }
                    sb.append(middlePart);
                }

                return sb.toString();
            }

        }

        /**
         * 生成 Space 名称的上下文参数
         */
        @Data
        @Builder
        @NoArgsConstructor
        @AllArgsConstructor
        public static class NamingContext {

            /**
             * 时间戳（毫秒） 如果为 null，则使用当前时间
             */
            private Long timestamp;

            /**
             * 时间偏移量（天数） 0: 当前 负数: 前几天（如 -1 表示昨天，-7 表示7天前） 正数: 后几天（如 1 表示明天，7 表示7天后）
             */
            private Integer offset;

        }

        /**
         * 生成完整的 Space 名称
         * @param context 命名上下文参数
         * @return 生成的 Space 名称
         */
        public String generateSpaceName(NamingContext context) {
            if (context == null) {
                throw new IllegalArgumentException("NamingContext cannot be null");
            }

            // 直接调用策略枚举的 generate 方法
            return strategy.generate(context, prefix, separator);
        }

        /**
         * 生成完整别名（兼容旧方法）
         * @deprecated 使用 {@link #generateSpaceName(NamingContext)} 替代
         */
        @Deprecated
        public String generateAlias(String timestamp) {
            // 将字符串时间戳转换为 Long（假设是 yyyyMMdd 格式）
            Long ts = null;
            try {
                if (timestamp != null && timestamp.length() == 8) {
                    LocalDateTime dateTime = LocalDateTime.parse(timestamp + "000000",
                            DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
                    ts = dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
                }
            }
            catch (Exception e) {
                // 解析失败，使用 null
            }

            NamingContext context = NamingContext.builder().timestamp(ts).build();
            return generateSpaceName(context);
        }

    }

}
