#!/bin/bash

# 搜索推荐系统Badcase排查脚本
# 用途: 全链路日志查询和追踪

# DataCenter服务域名
DATACENTER_DOMAIN="${DATACENTER_DOMAIN:-http://content.debugtest.info.jd.local:80/api/datacenter}"

# 颜色输出
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

# 打印分隔线
print_separator() {
    echo ""
    echo "================================================================"
    echo ""
}

# 打印标题
print_title() {
    echo -e "${GREEN}【$1】${NC}"
    echo ""
}

# 打印警告
print_warning() {
    echo -e "${YELLOW}警告: $1${NC}"
    echo ""
}

# 打印错误
print_error() {
    echo -e "${RED}错误: $1${NC}"
    echo ""
}

# 问题1: 定位有问题itemid出现的阶段
trace_itemid() {
    local item_id="$1"
    local request_id="$2"
    local pin="${3:-}"
    local trace_id="${4:-}"
    
    print_title "问题1: 追踪itemid=$item_id出现的阶段"
    
    if [ -z "$request_id" ] && [ -z "$trace_id" ]; then
        print_error "需要提供requestId或traceId至少一个"
        return 1
    fi
    
    # 步骤1: 查询接入层日志
    print_separator
    print_title "步骤1: 查询接入层日志 (/casLog)"
    
    local cas_log_response
    if [ -n "$request_id" ]; then
        cas_log_response=$(curl -s -X POST "$DATACENTER_DOMAIN/api/datacenter/casLog" \
            -H "Content-Type: application/json" \
            -d "{
                \"pre_state\": \"出入参\",
                \"requestId\": \"$request_id\",
                \"size\": 10000
            }")
    else
        print_warning "未提供requestId,跳过接入层日志查询"
    fi
    
    if [ -n "$cas_log_response" ]; then
        echo "$cas_log_response" | python3 -m json.tool 2>/dev/null || echo "$cas_log_response"
        
        # 检查是否包含有问题itemid
        if echo "$cas_log_response" | grep -q "$item_id"; then
            echo -e "${GREEN}✓ 接入层日志中包含itemid: $item_id${NC}"
        else
            echo -e "${RED}✗ 接入层日志中不包含itemid: $item_id${NC}"
        fi
    fi
    
    # 步骤2: 查询merger算法日志
    print_separator
    print_title "步骤2: 查询merger算法日志 (/algoTraceLog)"
    
    local algo_log_response
    if [ -n "$request_id" ]; then
        algo_log_response=$(curl -s -X POST "$DATACENTER_DOMAIN/api/datacenter/algoTraceLog" \
            -H "Content-Type: application/json" \
            -d "{
                \"bizId\": \"\",
                \"pin\": \"$pin\",
                \"requestId\": \"$request_id\",
                \"size\": 1
            }")
    fi
    
    if [ -n "$algo_log_response" ]; then
        echo "$algo_log_response" | python3 -m json.tool 2>/dev/null || echo "$algo_log_response"
        
        # 检查是否包含有问题itemid
        if echo "$algo_log_response" | grep -q "$item_id"; then
            echo -e "${GREEN}✓ merger层日志中包含itemid: $item_id${NC}"
            # 提取recall_channel和roadGroupName
            echo "$algo_log_response" | grep -o '"recall_channel":"[^"]*"' || true
            echo "$algo_log_response" | grep -o '"roadGroupName":"[^"]*"' || true
        else
            echo -e "${RED}✗ merger层日志中不包含itemid: $item_id${NC}"
        fi
    fi
    
    # 步骤3: 查询召回层日志
    print_separator
    print_title "步骤3: 查询召回层日志 (/recallLog)"
    
    local recall_log_response
    recall_log_response=$(curl -s -X POST "$DATACENTER_DOMAIN/api/datacenter/recallLog" \
        -H "Content-Type: application/json" \
        -d "{
            \"bizId\": \"\",
            \"pin\": \"$pin\",
            \"requestId\": \"${request_id:-}\",
            \"traceId\": \"${trace_id:-}\"
        }")
    
    if [ -n "$recall_log_response" ]; then
        echo "$recall_log_response" | python3 -m json.tool 2>/dev/null || echo "$recall_log_response"
        
        # 检查是否包含有问题itemid
        if echo "$recall_log_response" | grep -q "$item_id"; then
            echo -e "${GREEN}✓ 召回层日志中包含itemid: $item_id${NC}"
        else
            echo -e "${RED}✗ 召回层日志中不包含itemid: $item_id${NC}"
        fi
    fi
    
    # 总结
    print_separator
    print_title "定位结论"
    echo "请根据以上查询结果判断itemid首次出现的阶段:"
    echo "- 如果三层都包含: 召回层召回,需检查召回策略"
    echo "- 如果接入层和merger层包含,召回层不包含: 非召回产生,检查上游传入"
    echo "- 如果只有接入层包含: merger层问题,检查算法配置"
    echo "- 如果都不包含: 接入层过滤,检查过滤规则"
}

# 问题3: 检查曝光去重
check_exposure_dedup() {
    local pin="$1"
    local item_id="$2"
    local request_id="${3:-}"
    
    print_title "问题3: 检查曝光去重机制"
    
    if [ -z "$pin" ]; then
        print_error "需要提供用户pin"
        return 1
    fi
    
    # 查询召回层日志
    print_separator
    print_title "步骤1: 查询召回层日志 (/recallLog)"
    
    local recall_log_response
    recall_log_response=$(curl -s -X POST "$DATACENTER_DOMAIN/api/datacenter/recallLog" \
        -H "Content-Type: application/json" \
        -d "{
            \"bizId\": \"\",
            \"pin\": \"$pin\",
            \"requestId\": \"${request_id:-}\",
            \"traceId\": \"\"
        }")
    
    if [ -z "$recall_log_response" ]; then
        print_error "未查询到召回日志"
        return 1
    fi
    
    echo "$recall_log_response" | python3 -m json.tool 2>/dev/null || echo "$recall_log_response"
    
    # 提取filter字段
    print_separator
    print_title "步骤2: 检查曝光去重filter字段"
    
    echo "查找包含'filter'的key:"
    echo "$recall_log_response" | grep -o '"[^"]*filter[^"]*"' | sort -u
    
    # 检查7天曝光过滤
    print_separator
    print_title "步骤3: 检查7天曝光过滤"
    
    local expo_filter
    expo_filter=$(echo "$recall_log_response" | grep -o '"navi_filter_user_history_7_days_expo":\[[^]]*\]')
    
    if [ -n "$expo_filter" ]; then
        echo "7天曝光过滤列表:"
        echo "$expo_filter" | python3 -m json.tool 2>/dev/null || echo "$expo_filter"
        
        if [ -n "$item_id" ]; then
            if echo "$expo_filter" | grep -q "$item_id"; then
                echo -e "${GREEN}✓ 重复itemid在7天曝光过滤列表中${NC}"
                echo "→ 说明去重机制正常,但filter未正确传递到召回结果过滤"
            else
                echo -e "${RED}✗ 重复itemid不在7天曝光过滤列表中${NC}"
                echo "→ 说明曝光数据未正确记录到filter"
            fi
        fi
    else
        echo -e "${YELLOW}未找到7天曝光过滤字段${NC}"
    fi
    
    # 检查其他filter字段
    print_separator
    print_title "步骤4: 检查其他曝光过滤字段"
    
    echo "$recall_log_response" | grep -E '"filters_[^"]+":' | while read -r line; do
        echo "$line"
    done
    
    # 分析结论
    print_separator
    print_title "分析结论"
    echo "根据filter字段检查结果:"
    echo "1. 如果重复itemid在filter中: 检查merger层是否正确应用filter"
    echo "2. 如果重复itemid不在filter中:"
    echo "   - 检查用户曝光日志是否正常上报"
    echo "   - 检查jimKey配置是否正确"
    echo "   - 检查filter时间窗口设置"
}

# 显示帮助信息
show_help() {
    echo "搜索推荐系统Badcase排查脚本"
    echo ""
    echo "用法:"
    echo "  $0 <command> [options]"
    echo ""
    echo "命令:"
    echo "  trace_itemid <item_id> <request_id> [pin] [trace_id]"
    echo "      追踪itemid在哪个阶段出现"
    echo ""
    echo "  check_exposure_dedup <pin> [item_id] [request_id]"
    echo "      检查曝光去重机制是否生效"
    echo ""
    echo "  help"
    echo "      显示此帮助信息"
    echo ""
    echo "环境变量:"
    echo "  DATACENTER_DOMAIN  DataCenter服务域名 (默认: http://localhost:8080)"
    echo ""
    echo "示例:"
    echo "  # 追踪itemid出现阶段"
    echo "  $0 trace_itemid 46302400 b9110731-71b4-4f01-a64b-01773ea84935 jd_5d4435e1332b1"
    echo ""
    echo "  # 检查曝光去重"
    echo "  $0 check_exposure_dedup jd_TpvyYpaqcWQV 10074748207269"
    echo ""
    echo "  # 设置自定义域名"
    echo "  DATACENTER_DOMAIN=http://your-domain.com $0 trace_itemid 46302400 <request_id>"
}

# 主函数
main() {
    local command="$1"
    
    case "$command" in
        trace_itemid)
            trace_itemid "$2" "$3" "$4" "$5"
            ;;
        check_exposure_dedup)
            check_exposure_dedup "$2" "$3" "$4"
            ;;
        help|--help|-h)
            show_help
            ;;
        *)
            print_error "未知命令: $command"
            show_help
            exit 1
            ;;
    esac
}

# 执行主函数
main "$@"
