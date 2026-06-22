# 推荐系统架构说明

## 系统概述
搜索推荐系统采用三层架构,负责从内容召回、算法排序到最终返回的完整链路。

---

## 服务调用链路

```
┌─────────────────────────────────────────────────────────────┐
│                      客户端请求                              │
└──────────────────────┬──────────────────────────────────────┘
                       │
                       ▼
┌─────────────────────────────────────────────────────────────┐
│          接入层: content_access_service                      │
│  - 接收客户端请求                                            │
│  - 参数校验和转换                                            │
│  - 调用merger算法层                                          │
│  - 返回最终结果                                              │
│                                                              │
│  日志索引: content_rec_access_log (72分片)                   │
└──────────────────────┬──────────────────────────────────────┘
                       │
                       ▼
┌─────────────────────────────────────────────────────────────┐
│       算法策略层: merger (ai-merge-engine-live)              │
│  - 召回结果合并                                              │
│  - 算法排序和打分                                            │
│  - 策略控制(去重、打散等)                                     │
│  - AB实验路由                                                │
│                                                              │
│  日志索引:                                                   │
│  - content_rec_algo_log (72分片)                             │
│  - content_rec_algo_debug_log (72分片)                       │
└──────────────────────┬──────────────────────────────────────┘
                       │
                       ▼
┌─────────────────────────────────────────────────────────────┐
│       召回服务: recall-basic-engine                          │
│  - DAG 图执行引擎 (anyflow)                                  │
│  - 66个 FlowProcessor 节点                                   │
│  - 多路召回(ICF、SWING、freq、hot...)                        │
│  - 曝光去重过滤                                              │
│  - 召回结果返回                                              │
│  - 配置中心: DUCC (longpolling.ducc.jd.local)                │
│                                                              │
│  日志索引: content_pv_log (128分片)                          │
└─────────────────────────────────────────────────────────────┘
```

---

## 服务职责详解

### 1. 接入层 (content_access_service)

**服务名**: 
- `content_access_service`
- `flow-content-access-service`

**主要职责**:
1. **请求接收**: 接收客户端HTTP请求
2. **参数处理**: 参数校验、转换、默认值填充
3. **服务调用**: 调用merger算法服务
4. **结果返回**: 将算法结果返回给客户端
5. **日志记录**: 记录完整的request和response

**关键参数**:
- `pin`: 用户ID
- `bizId`: 业务ID
- `pageSize`: 请求数量
- `uuid`: 设备ID
- `channel`: 频道(FRONTPAGE)
- `subChannel`: 子频道

**日志特点**:
- 记录完整的出入参
- 包含AB实验标签(abTag)
- 记录请求耗时

---

### 2. 算法策略层 (merger)

**服务名**: `ai-merge-engine-live`

**主要职责**:
1. **结果合并**: 合并多路召回结果
2. **算法排序**: 使用CTR/CVR模型打分排序
3. **策略控制**: 
   - 去重策略
   - 打散策略
   - 多样性控制
4. **AB实验**: 根据实验配置路由到不同策略
5. **调试日志**: 记录算法执行过程中的详细信息

**关键概念**:
- **recall_channel**: 召回渠道(如"SKU"、"ICF"等)
- **roadGroupName**: 召回路名称
- **recallScore**: 召回分数
- **modelScore**: 模型分数
  - `ctr_logits`: CTR预测分数
  - `cvr_logits`: CVR预测分数
  - `combine_task_logits`: 综合分数
- **poolId**: 池子ID
- **expids**: AB实验ID列表

**日志特点**:
- `content_rec_algo_log`: 结构化日志,包含完整的request/response
- `content_rec_algo_debug_log`: 文本日志,记录详细的执行过程和错误信息

---

### 3. 召回服务 (recall-basic-engine)

**服务名**: `recall-basic-engine`

**主要职责**:
1. **多路召回**: 
   - ICF (Item Collaborative Filtering)
   - UCF (User Collaborative Filtering)
   - 热度召回
   - 实时召回
   - 等等...
2. **曝光去重**: 根据用户历史曝光记录过滤
3. **召回结果**: 返回召回的item列表

**关键概念**:
- **recall_result**: 召回的SKU/item列表
- **group**: 召回组(如"botbar-recall-lbht")
- **曝光去重filter**: 
  - `navi_filter_user_history_7_days_expo`: 7天曝光过滤
  - `filters_ROAM_navi_fake_expo`: 导航假曝光过滤
  - `filters_ROAM_down_page_expo`: 下拉页曝光过滤
  - `filters_ROAM_realshow_expo`: 真实展示曝光过滤
- **jimKey**: 曝光过滤的存储key

**日志特点**:
- 记录召回结果
- 记录曝光去重信息
- 记录用户历史曝光数据

---

## 数据流转

### 完整请求流程

```
1. 客户端发送请求
   ↓
2. 接入层接收请求,记录request日志
   ↓
3. 接入层调用merger服务
   ↓
4. merger调用recall服务获取召回结果
   ↓
5. recall服务执行召回,记录召回日志
   ↓
6. merger合并多路召回结果,执行排序策略
   ↓
7. merger记录算法日志(request/response)
   ↓
8. 接入层收到merger返回结果
   ↓
9. 接入层记录response日志
   ↓
10. 返回结果给客户端
```

### trace_id传递

全链路使用trace_id/requestId进行链路追踪:
- **接入层**: `trace_id`, `requestId`
- **算法层**: `traceId`, `requestId` (注意大小写差异)
- **召回层**: `trace_id`, `request_id` (注意下划线)

---

## 日志关联关系

### 通过requestId关联
```
content_rec_access_log.requestId
    ↓
content_rec_algo_log.requestId
    ↓
content_pv_log.request_id (注意下划线)
```

### 通过trace_id关联
```
content_rec_access_log.trace_id
    ↓
content_rec_algo_log.traceId (注意大小写)
    ↓
content_pv_log.trace_id
```

---

## AB实验体系

### 实验ID格式
- `IEV|MIXTAG_IEVR,IEV_N_S3_R,...` (算法实验)
- `IE|MIXTAG_IER,IE_GW_L1_R,...` (网关实验)

### 实验标签
存储在接入层日志的response.abTag中:
```json
{
  "abTag": {
    "algoExpIds": "IEV|MIXTAG_IEVR,...",
    "expIds": "IE|MIXTAG_IER,...",
    "mergeAlias": "gray-ware-v8-prefetch-ht",
    "mergeMethod": "recommend"
  }
}
```

---

## 关键配置

### 固定参数
所有服务调用使用固定参数:
- `client_id`: `recall-engine-forcontent`
- `pos_id`: `1329385`

### 池子ID (poolId)
- `1501`: 首页推荐池
- `1401`: 导航推荐池
- `1207`: 其他推荐池
- `1188`: 活动推荐池

### 业务ID (bizId)
- `40000006`: 首页推荐
- `40000001`: 导航推荐
- `10000500`: 活动推荐

---

## 排查注意事项

1. **时间同步**: 各服务日志的时间戳可能存在毫秒级差异
2. **字段命名**: trace_id/traceId, request_id/requestId在不同服务中命名不同
3. **JSON解析**: request和response字段存储为字符串,需要二次解析
4. **日志延迟**: 日志写入ES可能有秒级延迟
5. **分片路由**: 大分片数索引(128分片)查询时需要考虑路由策略
