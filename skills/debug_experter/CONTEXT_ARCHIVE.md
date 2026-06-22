# 调试专家工具链 - 上下文存档

## 📅 创建时间
2026-06-01

## 🎯 项目概述
为搜索推荐系统创建badcase排查工具链,包含完整的文档、脚本和特征查询工具。

---

## 🏗️ 系统架构

### 服务调用链路
```
接入层(content_access_service) → merger(算法策略层) → recall-basic-engine(召回服务)
```

### 日志存储(ES 7.17.4)
| 索引名称 | 服务 | 分片数 | 用途 |
|---------|------|--------|------|
| content_rec_access_log | 接入服务 | 72 | 出入参日志 |
| content_rec_algo_log | merger算法 | 72 | 算法Trace日志 |
| content_rec_algo_debug_log | merger调试 | 72 | 调试日志 |
| content_pv_log | 召回服务 | 128 | 召回结果和曝光去重 |

---

## 🔧 DataCenter HTTP服务

### 服务信息
- **域名**: `http://content.debugtest.info.jd.local:80/api/datacenter/`
- **固定参数**:
  - `client_id`: `recall-engine-forcontent`
  - `pos_id`: `1329385`

### 接口列表(9个)

#### 基础数据查询(5个)
1. **/item** - Item信息查询
2. **/sku** - SKU信息查询
3. **/user** - 用户信息查询
4. **/item_author** - Item作者信息查询
5. **/item_sku** - Item-SKU关联查询

#### 日志查询(4个)
6. **/casLog** - 接入服务日志
7. **/algoTraceLog** - 算法Trace日志
8. **/algoDebugLog** - 算法Debug日志
9. **/recallLog** - 召回日志

### ⚠️ 重要接口调用规范

**所有接口统一使用**:
```json
{
  "client_id": "recall-engine-forcontent",
  "pos_id": 1329385,
  "item_id": [...],
  "use_client": true,
  "field_id": [
    {"feature_name": "feature_name_1", "field_id": 123},
    {"feature_name": "feature_name_2", "field_id": 456}
  ]
}
```

**关键规则**:
1. ✅ 必须设置 `use_client: true`
2. ✅ 必须使用 `field_id` 数组格式
3. ✅ `feature_name` 必须与特征定义文件中的名称**完全一致**
4. ❌ `/item_author` 接口除外(使用独立的 `item_id` 和 `author_id` 参数)

### 📋 bizId 映射

**大接口**: `40000006`（直播-大接口直播间+sku）

bizId 映射表位置: `/Users/zhangkun9/WorkSpace/xingyun/recommend_debugger/src/views/recommend/utils.js` 中的 `bizIdOptions` 对象

常用 bizId:
| bizId | 场景 |
|-------|------|
| 40000006 | 直播-大接口直播间+sku |
| 40000001 | 视频-底导 |
| 11000000 | 视频-通用沉浸式 |
| 21000000 | 直播-通用沉浸式 |

### 🔍 algoTraceLog 查询规范

**查询参数**:
- 必须带上 `bizId` 参数
- 查询特定 requestId 时: `{"requestId": "xxx", "bizId": "xxx", "size": 1}`
- 查询用户记录时: `{"pin": "xxx", "bizId": "xxx", "size": 100}`

**结果结构** (`resultList[0]`):
- **顶层字段**: `app`, `request`, `response`, `bizId`, `pin`, `requestId`, `reqCostTime`, `timestamp`, `env`, `system`, `group`, `uuid`, `dt`, `logId`, `request_id`, `searchQuery`, `dataVersion`, `dataType`
- **response 字段**: `itemId` (数组), `score` (数组), `itemAttr` (数组), 及其他业务字段
- **itemAttr 关键字段**: `id`, `author_id`, `recall_channel`, `recallScore`, `score`, `poolId`, `roadGroupName`, `extData`, `rankerScore`, `modelScore`, `status`

### 🔍 详情日志查询

Trace 日志分为两类：
- **请求 Trace Log**：使用 `requestId` 查询
- **详情日志**：使用 `requestKey` 查询，格式为 `{bizId}-{requestId}-{type}`

**6种详情类型**:

| type | 说明 | 主字段 |
|------|------|--------|
| `reRankerDetail` | 重排详情 | `reRankerDetail.propertyDetail` (itemId, score), `policyDetail` (6个策略数组) |
| `userProfile` | 用户画像 | `userFeatureMap` (约20个用户特征) |
| `postRankResult` | 后排序结果 | `postRankerPolicyDetail.policyDetail` (5个策略数组) |
| `requestContext` | 请求上下文 | `sub_graph_monitor` (19个子图), `all_exp_params` |
| `stageScoreInfo` | 阶段分数 | 9个分数数组 |
| `stageSkuInfo` | 阶段SKU信息 | 16个SKU字段数组 |

**stageResultInfo**: `stageScoreInfo` 和 `stageSkuInfo` 合并后的结果，共 25 个字段数组。

**文档位置**: `references/detail_logs_index.md`

---

## 📊 特征定义文档

### 文件位置
- **Item特征**: `./content_feature_data.csv`
  - 2918个特征
  - 包含: 直播、视频、主播、SKU、商品等
  
- **User特征**: `./content_feature_user_data.csv`
  - 1425个特征
  - 包含: 用户行为、兴趣等

### CSV格式
```
dataSourceName,entityTypeCnName,featureCnName,featureEnName,featureId
```

### 特征查询工具
**位置**: `debug_experter/scripts/search_features.sh`

**使用方法**:
```bash
# 搜索特征
./debug_experter/scripts/search_features.sh search 关键词 [item|user]

# 按实体类型查询
./debug_experter/scripts/search_features.sh entity 直播

# 列出所有实体类型
./debug_experter/scripts/search_features.sh list_types
```

---

## 🎯 常见特征速查表

### 直播间特征
| 特征中文名 | feature_name | field_id | 说明 |
|----------|--------------|----------|------|
| 直播间标题 | real_live_title_v3 | 32362 | 直播间完整标题 |
| 直播间状态 | status | 22317 | 0-未开始,1-准备中,2-直播中,3-已结束 |
| 直播观看pv | hp_live_view_pv_1d | 64982 | 需要权限 |
| 直播间累计观看人数 | live_spectator_num | 23009 | 累计观看UV |

### SKU特征
| 特征中文名 | feature_name | field_id | 说明 |
|----------|--------------|----------|------|
| SKU标题 | sku_title | 7 | 商品名称 |
| 品牌 | brand | 21 | 品牌名称 |
| 类目 | category | 26 | 三级类目 |
| 价格 | price | 27 | 商品价格 |

**注意**: SKU的cid1/cid2/cid3特征field_id需要业务方提供

---

## 🔍 Badcase排查范围

### 已实现排查
1. **问题1**: 有问题itemid是在哪个阶段出现的?
   - 通过trace_id/requestId串联全链路日志
   - 依次查询: 接入层 → merger层 → 召回层

2. **问题3**: 一段时间内为什么推荐重复的结果?
   - 检查recallLog中的filter字段
   - 分析曝光去重机制

### 暂缓排查
- ~~问题2: 一页推荐里为什么有重复或相似的结果?~~
- ~~问题4: 为什么总是给特定的人推荐某种类型的结果?~~

---

## 💡 实战经验总结

### 特征查询关键点
1. **feature_name必须使用注册全名**
   - ✅ 正确: `real_live_title_v3`
   - ❌ 错误: `live_title` (简称)

2. **权限问题**
   - 错误: `unauthorized fieldId was called`
   - 解决: 使用其他有权限的特征,或申请权限

3. **查询返回空**
   - 可能原因: item不存在、特征数据未更新、直播间已结束
   - 解决: 验证item_id,查询其他特征

### 常见错误处理
| 错误 | 原因 | 解决方案 |
|------|------|---------|
| 500 Internal Server Error | 参数格式错误或field_id不存在 | 检查JSON格式,确认field_id有效 |
| unauthorized fieldId | 没有访问权限 | 换其他特征或申请权限 |
| 查询返回空 {} | item不存在或特征数据缺失 | 验证item_id,查询其他特征 |

---

## 📁 文件结构

```
debug_experter/
├── SKILL.md                              # 主skill文档(630行)
├── CONTEXT_ARCHIVE.md                    # 上下文存档(本文件)
├── references/                           # 参考资料
│   ├── api_reference.md                  # HTTP接口文档(450行)
│   ├── es_mapping.md                     # ES日志mapping说明(300行)
│   └── architecture.md                   # 系统架构说明(249行)
└── scripts/                              # 脚本工具
    ├── trace_chain.sh                    # 全链路追踪脚本(286行)
    └── search_features.sh                # 特征查询工具(211行)
```

---

## 🔑 关键决策记录

### 1. 接口调用规范统一
- **决策**: 所有接口统一使用 `use_client: true` 和 `field_id` 方式
- **原因**: 简化调用,避免旧的 `level_one/level_two` 混淆
- **时间**: 2026-06-01

### 2. 特征查询策略
- **决策**: 找不到特征时直接让用户提供feature_name和field_id
- **原因**: 提高效率,避免反复尝试
- **时间**: 2026-06-01

### 3. Badcase排查范围
- **决策**: 先实现问题1和问题3,暂缓问题2和问题4
- **原因**: 优先级排序,先解决核心问题
- **时间**: 2026-05-30

---

## 🚀 使用示例

### 查询直播间标题
```bash
curl -s -X POST http://content.debugtest.info.jd.local:80/api/datacenter/item \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "item_id": [45555901],
    "use_client": true,
    "field_id": [
      {"feature_name": "real_live_title_v3", "field_id": 32362}
    ]
  }'
```

### 查询直播间状态
```bash
curl -s -X POST http://content.debugtest.info.jd.local:80/api/datacenter/item \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "item_id": [45966849],
    "use_client": true,
    "field_id": [
      {"feature_name": "status", "field_id": 22317}
    ]
  }'
```

### 查询SKU特征
```bash
curl -s -X POST http://content.debugtest.info.jd.local:80/api/datacenter/sku \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "item_id": ["100197048237"],
    "use_client": true,
    "field_id": [
      {"feature_name": "sku_title", "field_id": 7},
      {"feature_name": "brand", "field_id": 21},
      {"feature_name": "category", "field_id": 26},
      {"feature_name": "price", "field_id": 27}
    ]
  }'
```

---

## 📝 待办事项

### 需要补充
- [ ] SKU的cid1/cid2/cid3特征field_id(需要业务方提供)
- [ ] 更多直播间特征的权限申请
- [ ] 问题2和问题4的排查流程(暂缓)

### 可以优化
- [ ] 添加更多实际排查案例
- [ ] 完善特征速查表
- [ ] 添加自动化排查脚本

---

## 📞 联系方式

如有问题或需要更新特征定义:
1. 使用 `search_features.sh` 搜索特征
2. 或直接提供 `feature_name` 和 `field_id`

---

**最后更新**: 2026-06-01  
**维护者**: AI Assistant  
**版本**: v1.0
