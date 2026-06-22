# 调试专家工具链 - 会话总结

## 创建时间
2026-06-01

## 核心知识

### 1. 系统架构
```
接入层(content_access_service) → merger(算法策略层) → recall-basic-engine(召回服务)
```

### 2. 日志存储
| 索引 | 服务 | 用途 |
|------|------|------|
| content_rec_access_log | 接入服务 | 出入参日志 |
| content_rec_algo_log | merger算法 | 算法Trace日志 |
| content_rec_algo_debug_log | merger调试 | 调试日志 |
| content_pv_log | 召回服务 | 召回结果和曝光去重 |

### 3. DataCenter HTTP服务
- **域名**: `http://content.debugtest.info.jd.local:80/api/datacenter/`
- **固定参数**: `client_id=recall-engine-forcontent`, `pos_id=1329385`
- **9个接口**: /item, /sku, /user, /item_author, /item_sku, /casLog, /algoTraceLog, /algoDebugLog, /recallLog

### 4. bizId 映射
- **大接口**: `40000006`（直播-大接口直播间+sku）
- **重要**: 40000000 不是大接口
- 完整映射: `references/bizid_bpc_mapping.md`

### 5. 关键规则
- 查询 algoTraceLog 时必须带上 `bizId` 参数
- `/item_author` 接口不使用 `use_client` 和 `field_id`
- 所有其他接口统一使用 `use_client: true` 和 `field_id` 数组格式

## 日志查询规范

### 请求 Trace Log vs 详情日志
- **请求 Trace Log**: 使用 `requestId` 查询
- **详情日志**: 使用 `requestKey` 查询，格式为 `{bizId}-{requestId}-{type}`

### 6种详情类型
| type | 说明 |
|------|------|
| reRankerDetail | 重排详情 |
| userProfile | 用户画像 |
| postRankResult | 后排序结果 |
| requestContext | 请求上下文 |
| stageScoreInfo | 阶段分数信息 |
| stageSkuInfo | 阶段SKU信息 |

### stageResultInfo
- `stageScoreInfo` 和 `stageSkuInfo` 合并后称为 `stageResultInfo`
- 共 25 个字段数组（9个分数 + 16个SKU）
- 需分别查询后合并

### 召回日志特殊规则
- `recallLog` 查询 requestId 用参数 `requestId`（不是 `request_id`）
- 一个 requestId 可能返回**多条**记录（不同 bizId/group）
- `recall_result` 是逗号分隔的字符串
- 返回格式为 `{resultList: [...]}`，不是 ES 原生格式

### 召回日志关键字段
- `recall_result`: 召回结果 ID 列表
- `request_log`: 召回服务请求参数
- `bizId`: 召回服务请求的业务场景 ID
- `trace_id`: 用于串联全链路日志
- 带 `filter` 的 key: 过滤数据，排查问题重要
- 带 `expo` 的数据: 曝光过滤数据
- 带 `jimKey` 的 key: 可查询 JimDB

### casLog pre_state 值类型
| pre_state | 说明 |
|-----------|------|
| 算法接口返回 | 算法层返回结果 |
| 出入参 | 请求出入参 |
| 多权益-原始入参 | 多权益原始请求参数 |
| act配置 | 活动配置 |
| 推荐路结果 | 推荐路结果 |
| PreOp | 预处理操作 |
| MultiRecommendOp | 多推荐操作 |
| FilterOp | 过滤操作 |
| PostOp | 后处理操作 |
| PkOp | PK操作 |
| 策略召回-异常 | 策略召回异常 |

### algoDebugLog 查询
- 用 `requestId` 和 `traceId` 分别查询，合并去重后按 `logTimestamp` 排序
- `size: 10000` 可能返回大量记录

## 日志格式文档位置

所有日志格式文档位于 `references/` 目录：

| 文档 | 说明 |
|------|------|
| LOG_FORMAT_INDEX.md | 日志格式索引 |
| detail_logs_index.md | 详情日志查询索引 |
| cas_log_format.md | 接入层日志格式 |
| cas_log_pre_state_values.md | casLog pre_state 值类型 |
| algotrace_log_format.md | 算法 Trace 日志格式 |
| algodebug_log_format.md | 算法 Debug 日志格式 |
| recall_log_format.md | 召回层日志格式 |
| rerankerdetail_log_format.md | 重排详情日志格式 |
| userprofile_log_format.md | 用户画像日志格式 |
| postrankresult_log_format.md | 后排序结果日志格式 |
| requestcontext_log_format.md | 请求上下文日志格式 |
| stage_logs_format.md | 阶段结果日志格式 |
| bizid_notes.md | bizId 映射备注 |

## 已更新的文档

| 文档 | 更新内容 |
|------|----------|
| SKILL.md | 添加详情日志查询说明 |
| CONTEXT_ARCHIVE.md | 添加 bizId 映射、详情日志知识 |
| references/api_reference.md | 更新 algoTraceLog 接口文档 |
