---
name: search-rec-debugger
description: >
  搜索推荐系统问题排查入口。当用户提到搜索推荐、badcase、召回、排序、曝光去重时触发。
---

# 搜索推荐系统 Badcase 排查

## 缺信息时先追问

- 不要把追问当默认第一步。只有缺失的信息会阻断下一步定位动作时，才使用 `clarify`。
- 如果还可以先做问题归类、排查入口判断或说明下一步需要哪类证据，就先继续，不要先追问。
- 如果缺少 `requestId`、`traceId`、`itemId`、截图等关键锚点，且没有它们就无法继续，再追问。
- 优先使用 `clarify` 工具发起结构化追问，让用户直接选入口或补关键信息。
- 第一轮不要问一大串字段，只问一个“入口问题”。
- 第一轮默认使用 `choices`，而不是开放式大段问答。
- `choices` 建议优先围绕“用户现在能提供什么”来设计，而不是围绕完整排查表单来设计。
- 可优先追问的内容包括：
  - 当前手里有什么：`requestId` / `traceId` / `itemId` / 截图
  - 期望排查什么：召回少了、排序异常、重复曝光、指定 item 没出
  - 问题发生时间：精确时间点或时间范围
- 不要因为信息不全就直接跳到某一层日志下结论；先缩小入口再继续。

### 最小必要信息原则

- 查全链路：优先只要 `requestId` 或 `traceId`
- 从截图反查：优先只要截图
- 验证某个 item：优先只要 `itemId/skuId`
- `pin`、时间范围、场景不是默认必问项；只有当前排查步骤明确依赖时再追问
- 如果用户只是说“结果不对 / 排序怪 / 重复了”，先自行判断问题方向，不要立刻追问一轮

### 明确禁止

- 禁止输出“复制下面模板并填写”。
- 禁止把 `pin / 时间范围 / 场景 / requestId / itemId / 截图` 一次性作为文本清单发给用户。
- 禁止在第一轮就给标准排查流程说明；先收一个入口，再继续。
- 禁止为了补全“完整排查包”而连续追问多个非必要字段。

### 推荐第一问

- 只有在当前没有任何可执行锚点时，才使用这条入口追问。
- `question`: `你现在最方便提供哪类信息？`
- `choices`: `["requestId / traceId", "异常 itemId / skuId", "问题截图", "只有现象描述"]`

### 推荐第二问示例

- 如果用户选择 `只有现象描述`
  - `question`: `更像哪一类问题？`
  - `choices`: `["重复推荐", "漏召回 / 没出结果", "排序异常", "出现了不该出现的 item"]`
- 如果用户选择 `requestId / traceId`
  - 直接开放式追问：`发我一个 requestId 或 traceId 就行`

### 现象类问题默认做法

- `只有现象描述` 不是立即继续追问更多字段的信号；先做问题分类
- 用户说“重复推荐”时，先默认走去重 / filter / 曝光链路
- 用户说“没出内容”时，先默认走召回 / 排序链路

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
