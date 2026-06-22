---
name: search-rec-debugger
description: >
  搜索推荐系统问题排查入口。当用户提到搜索推荐、badcase、召回、排序、曝光去重时触发。
---

# 搜索推荐系统 Badcase 排查

## 系统架构

```
接入层(content_access_service) → merger(算法策略层) → recall-basic-engine(召回服务)
```

| 日志层 | 接口 | 索引 | 查询用哪个ID |
|--------|------|------|-------------|
| 接入层 | `/casLog` | content_rec_access_log | **BPC** (activity_id) |
| 算法层 | `/algoTraceLog` | content_rec_algo_log | **bizId** |
| 召回层 | `/recallLog` | content_pv_log | **bizId** |

**DataCenter**: `http://content.debugtest.info.jd.local:80/api/datacenter/` | `client_id=recall-engine-forcontent`, `pos_id=1329385`

## 排查模式（4个子skill）

| 模式 | Skill | 触发词 |
|------|-------|--------|
| 全链路追踪 + 详情 | `search-rec-trace` | requestId、全链路、stageResult、详情日志 |
| 召回配置 + 去重 | `search-rec-config` | 召回配置、DUCC、召回为空、曝光去重、重复推荐 |
| 手机截图 | `search-rec-screenshot` | 截图、手机画面 |
| 特征查询 | `search-rec-feature` | SKU特征、Item特征、类目 |

## 展示格式

### casLog
```
request_time  pre_state  pin  activity_id  request_id  trace_id  business_line
```

### algoTraceLog
```
time  dataVersion  pin  bizId  requestId  cost  items(N): [id1, id2, ...]
```

## 关键参考

- **Skill索引**: `references/skills_index.md` — 所有skill的完整说明
- bizId→BPC: `references/bizid_bpc_mapping.md`
- casLog 参数: `references/api_reference.md`
- 截图样本库: `references/screenshot_debug_flow.md`
- SKU特征: `references/sku_feature_reference.md`
- Item特征: `references/item_feature_reference.md`
- recall-basic-engine: `references/recall_basic_engine.md`
- 召回配置排查: `memory/recall-config-debug-flow.md`
- DUCC 工具: `scripts/ducc_config_loader.py`
