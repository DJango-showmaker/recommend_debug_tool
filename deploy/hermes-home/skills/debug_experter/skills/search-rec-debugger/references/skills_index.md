# 排查 Skill 索引

## 基础入口

### search-rec-debugger
- **触发**: 搜索推荐、badcase、召回、排序、曝光去重
- **内容**: 系统架构、日志接口速查、bizId↔BPC映射、展示格式、references索引
- **大小**: 53行

## 子 Skill（4个）

### 1. search-rec-trace — 全链路追踪 + 详情日志
- **触发**: requestId查询、itemId定位、全链路、stageResult、详情日志
- **覆盖日志（7种）**:
  - 全链路: `/casLog` `/algoTraceLog` `/recallLog`
  - 详情: `stageScoreInfo` `stageSkuInfo` `reRankerDetail` `userProfile` `postRankResult` `requestContext`
- **展示格式**:
  - casLog: `request_time pre_state pin activity_id request_id trace_id business_line`
  - algoTraceLog: `time dataVersion pin bizId requestId cost items(N): [id1, ...]`
- **大小**: 72行

### 2. search-rec-config — 召回配置排查 + 曝光去重
- **触发**: 召回配置、DUCC、召回为空、曝光去重、重复推荐
- **能力**:
  - recallLog异常 → roadGroupName → anyflow.graph.global.list → DAG → DUCC配置
  - 曝光去重: 查filter字段 → 分析失效原因
  - DUCC工具: `scripts/ducc_config_loader.py`
- **DUCC环境**: pre(618) mainpage_prod(321) video_prod(164) live_channel_prod(53) dianping_prod(166)
- **大小**: 77行

### 3. search-rec-screenshot — 手机截图排查
- **触发**: 截图、手机画面
- **流程**: PIL匹配样本库 → OCR/EXIF/文件名提取时间 → casLog → 全链路
- **场景匹配**: 自动匹配，不等确认
- **大小**: 48行

### 4. search-rec-feature — SKU + Item特征查询
- **触发**: SKU特征、Item特征、直播间标题、类目查询
- **规则**: 先grep CSV → 再调API
- **数据源**:
  - SKU: `public_sku_feature_data.csv` (230个)
  - Item: `content_feature_data.csv` (2917个)
- **接口**: `/api/datacenter/item`
- **常用特征**: cid1/cid2/cid3, sku_title, brand, price, real_live_title_v3, status
- **大小**: 68行

## 时间参数速查

| 接口 | 参数 | 格式 |
|------|------|------|
| `/casLog` | `request_time` | `"yyyy-MM-dd HH:mm:ss.SSS,HH:mm:ss.SSS"` |
| `/algoTraceLog` | `timestampStart`/`End` | Long 毫秒 |

## 关联脚本

| 脚本 | 用途 |
|------|------|
| `scripts/ducc_config_loader.py` | DUCC配置拉取 |
| `scripts/search_features.sh` | 特征搜索 |
| `scripts/bpc_cct/` | BPC-CCT配置生成 |
