#!/bin/bash

# 特征查询工具
# 用途: 查询feature_name和field_id的对应关系

# 特征文件路径
ITEM_FEATURE_FILE="$(cd "$(dirname "$0")/../../.." && pwd)/content_feature_data.csv"
USER_FEATURE_FILE="$(cd "$(dirname "$0")/../../.." && pwd)/content_feature_user_data.csv"

# 颜色输出
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# 打印标题
print_title() {
    echo -e "${GREEN}【$1】${NC}"
    echo ""
}

# 打印分隔线
print_separator() {
    echo "------------------------------------------------------------------------"
}

# 查询Item特征
search_item_feature() {
    local keyword="$1"
    
    print_title "查询Item特征 (关键词: $keyword)"
    
    if [ ! -f "$ITEM_FEATURE_FILE" ]; then
        echo -e "${RED}错误: 找不到特征文件 $ITEM_FEATURE_FILE${NC}"
        return 1
    fi
    
    # 搜索特征
    echo -e "${BLUE}dataSourceName | 实体类型 | 特征中文名 | 特征英文名 | featureId${NC}"
    print_separator
    
    grep -i "$keyword" "$ITEM_FEATURE_FILE" | awk -F',' '{
        printf "%-40s | %-8s | %-20s | %-40s | %s\n", $1, $2, $3, $4, $5
    }' | head -50
    
    local count=$(grep -i "$keyword" "$ITEM_FEATURE_FILE" | wc -l)
    echo ""
    echo -e "${YELLOW}找到 $count 条匹配结果${NC}"
    
    if [ $count -gt 50 ]; then
        echo -e "${YELLOW}只显示前50条,请使用更精确的关键词${NC}"
    fi
}

# 查询User特征
search_user_feature() {
    local keyword="$1"
    
    print_title "查询User特征 (关键词: $keyword)"
    
    if [ ! -f "$USER_FEATURE_FILE" ]; then
        echo -e "${RED}错误: 找不到特征文件 $USER_FEATURE_FILE${NC}"
        return 1
    fi
    
    # 搜索特征
    echo -e "${BLUE}dataSourceName | 实体类型 | 特征中文名 | 特征英文名 | featureId${NC}"
    print_separator
    
    grep -i "$keyword" "$USER_FEATURE_FILE" | awk -F',' '{
        printf "%-40s | %-8s | %-20s | %-40s | %s\n", $1, $2, $3, $4, $5
    }' | head -50
    
    local count=$(grep -i "$keyword" "$USER_FEATURE_FILE" | wc -l)
    echo ""
    echo -e "${YELLOW}找到 $count 条匹配结果${NC}"
    
    if [ $count -gt 50 ]; then
        echo -e "${YELLOW}只显示前50条,请使用更精确的关键词${NC}"
    fi
}

# 查询所有特征
search_all_features() {
    local keyword="$1"
    
    print_title "查询所有特征 (关键词: $keyword)"
    
    echo -e "${BLUE}=== Item特征 ===${NC}"
    search_item_feature "$keyword"
    
    echo ""
    echo ""
    
    echo -e "${BLUE}=== User特征 ===${NC}"
    search_user_feature "$keyword"
}

# 按实体类型查询
search_by_entity_type() {
    local entity_type="$1"
    local feature_type="${2:-all}"
    
    print_title "按实体类型查询 (类型: $entity_type)"
    
    if [ "$feature_type" = "item" ] || [ "$feature_type" = "all" ]; then
        echo -e "${BLUE}=== Item特征 ===${NC}"
        grep -i ",$entity_type," "$ITEM_FEATURE_FILE" | awk -F',' '{
            printf "featureId: %s | 特征: %s (%s)\n", $5, $3, $4
        }' | head -30
        echo ""
    fi
    
    if [ "$feature_type" = "user" ] || [ "$feature_type" = "all" ]; then
        echo -e "${BLUE}=== User特征 ===${NC}"
        grep -i ",$entity_type," "$USER_FEATURE_FILE" | awk -F',' '{
            printf "featureId: %s | 特征: %s (%s)\n", $5, $3, $4
        }' | head -30
        echo ""
    fi
}

# 显示帮助信息
show_help() {
    echo -e "${GREEN}特征查询工具${NC}"
    echo ""
    echo "用法:"
    echo "  $0 <command> [options]"
    echo ""
    echo "命令:"
    echo "  search <keyword> [item|user]"
    echo "      搜索特征 (支持中文名、英文名、featureId)"
    echo "      示例: $0 search 直播间"
    echo "      示例: $0 search live_final_score item"
    echo ""
    echo "  entity <entity_type> [item|user|all]"
    echo "      按实体类型查询特征"
    echo "      示例: $0 entity 直播"
    echo "      示例: $0 entity 视频 item"
    echo ""
    echo "  list_types"
    echo "      列出所有实体类型"
    echo ""
    echo "  help"
    echo "      显示此帮助信息"
    echo ""
    echo "示例:"
    echo "  # 搜索包含'直播'的特征"
    echo "  $0 search 直播"
    echo ""
    echo "  # 搜索SKU相关特征(仅item)"
    echo "  $0 search sku item"
    echo ""
    echo "  # 查询'视频'实体的所有特征"
    echo "  $0 entity 视频"
    echo ""
    echo "  # 查询'主播'实体的item特征"
    echo "  $0 entity 主播 item"
}

# 列出所有实体类型
list_entity_types() {
    print_title "Item特征实体类型"
    awk -F',' 'NR>1 {print $2}' "$ITEM_FEATURE_FILE" | sort -u | while read type; do
        local count=$(awk -F',' -v t="$type" 'NR>1 && $2==t {count++} END {print count}' "$ITEM_FEATURE_FILE")
        echo "  - $type ($count 个特征)"
    done
    
    echo ""
    print_title "User特征实体类型"
    awk -F',' 'NR>1 {print $2}' "$USER_FEATURE_FILE" | sort -u | while read type; do
        local count=$(awk -F',' -v t="$type" 'NR>1 && $2==t {count++} END {print count}' "$USER_FEATURE_FILE")
        echo "  - $type ($count 个特征)"
    done
}

# 主函数
main() {
    local command="$1"
    
    case "$command" in
        search)
            if [ "$3" = "item" ]; then
                search_item_feature "$2"
            elif [ "$3" = "user" ]; then
                search_user_feature "$2"
            else
                search_all_features "$2"
            fi
            ;;
        entity)
            search_by_entity_type "$2" "$3"
            ;;
        list_types)
            list_entity_types
            ;;
        help|--help|-h)
            show_help
            ;;
        *)
            echo -e "${RED}未知命令: $command${NC}"
            show_help
            exit 1
            ;;
    esac
}

# 执行主函数
main "$@"
