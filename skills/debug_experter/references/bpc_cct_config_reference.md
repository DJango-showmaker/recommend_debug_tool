---
name: bpc-cct-config
description: 接入层 BPC(activityId)-CCT-bizId 配置完整文档，定期更新
metadata:
  type: reference
last_updated: 2026-06-01
---

# 接入层 BPC-CCT 配置文档

## 配置文件

| 字段 | 值 |
|------|-----|
| **路径** | `../bpc_cct_config` |
| **格式** | JSON，key 为 BPC activityId |
| **大小** | ~2MB |
| **更新频率** | 接入层发布时更新，需同步刷新此文档 |

## 架构关系

```
客户端请求 activityId (BPC-xxx)
         │
         ▼
    接入层(content_access_service) 查 BPC 配置
         │
         ▼
    遍历 BPC.ccts[]，每个 CCT 独立调用 merger
         │
         ▼
    merger 用 CCT.bizId 执行算法策略
         │
         ▼
    接入层 PK/合并各路结果 → 返回客户端
```

### 术语对照

| 术语 | 说明 | 出现位置 |
|------|------|---------|
| **BPC** | 接入层推荐点位，每个 BPC 是一个 activityId | 客户端请求 `activityId` |
| **activityId** | BPC 的唯一标识，如 `BPC-20230810-0001` | 请求参数、casLog `activity_id` |
| **CCT** | 一个 BPC 下的一路召回配置 | BPC.ccts[] |
| **bizId** | merger 算法层的业务场景 ID | CCT.bizId、algoTraceLog 查询参数 |
| **invokeType** | 调用类型：1=保量, 2=非保量, 3=混排+保量, 4/5/7=其他 | CCT.invokeType |
| **algorithmType** | 算法类型：JD_VIDEO/JD_LIVE/JD_TOPIC 等 | CCT.algorithmType |

## 配置规模

| 指标 | 数值 |
|------|------|
| BPC 总数 | 443 |
| CCT 总数 | 873 |
| 唯一 bizId | 179 个 |
| 唯一 algorithmType | 18 种 |
| 唯一 resourceType | 31 种 |

## BPC 顶层字段

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| `name` | string | ✅ | 点位名称，如"逛-沉浸式单feeds" |
| `location` | string(JSON) | 否 | 坑位配置 `{"1":"6,7,10","2":"1,2,5,8,9"}` |
| `pkAbilityCode` | string | 否 | PK能力码，如 `sort_local_call_location` |
| `ccts` | array | ✅ | CCT 召回配置列表 |
| `hookScene` | string | 否 | 钩子场景 |
| `scenes` | string | 否 | 场景配置 |
| `shuffle` | string | 否 | 是否随机打散 |

## CCT 字段（核心字段）

| 字段 | 类型 | 说明 | 示例 |
|------|------|------|------|
| `id` | string | CCT 唯一标识 | `CCT-2023-0810-0001` |
| `bizId` | string | **merger bizId，排查时必需** | `10000010` |
| `invokeType` | string | 调用类型 | `2` |
| `algorithmType` | string | 算法类型 | `JD_VIDEO` / `JD_LIVE` |
| `channel` | string | 渠道 | `ROAM` |
| `subChannel` | string | 子渠道 | `JX` |
| `poolId` | array | 池ID | `["56"]` |
| `filterCodes` | array | 过滤码列表 | `["CONTENT_OFFLINE","BLACK_LIST_FILTER"]` |
| `type` | string | 内容类型 | `1`(视频) / `2`(直播) |
| `resourceType` | string | 资源类型 | `VIDEO_FBL` / `LIVE_FBL` |
| `isDebug` | bool | 调试模式 | `false` |
| `enabled` | bool | 是否启用 | `null`=启用 |
| `expoFilter` | bool | 曝光过滤 | `null` |
| `fixFormat` | bool | 固定格式 | `false` |

## invokeType 含义

| invokeType | 含义 | CCT 数 |
|-----------|------|--------|
| `1` | 保量 | 23 |
| `2` | 非保量 | 603 |
| `3` | 混排+保量 | 43 |
| `4` | （待确认） | 21 |
| `5` | （待确认） | 12 |
| `7` | （待确认） | 17 |
| `8` | （待确认） | 4 |
| `12` | （待确认） | 6 |

## algorithmType 分布

| algorithmType | 说明 | CCT 数 |
|--------------|------|--------|
| `JD_VIDEO` | 视频算法 | 397 |
| `JD_LIVE` | 直播算法 | 282 |
| `JD_TOPIC` | 话题算法 | 64 |
| `JD_DIANPING_FRONTPAGE` | 点评首页 | 17 |
| `JD_COMMENT_LIST` | 评论列表 | 16 |
| `JD_COMMENT_PRODUCT` | 评论商品 | 11 |
| `JD_WARE_VIDEO` | 商品视频 | 12 |
| `JD_CONTENT_SEARCH` | 内容搜索 | 8 |
| `JD_QUESTION_ANSWER` | 问答 | 7 |
| 其他 | — | < 5 每个 |

## resourceType 分布（Top 10）

| resourceType | CCT 数 |
|-------------|--------|
| `VIDEO_STAND_BY` | 164 |
| `VIDEO_FBL` | 163 |
| `LIVE_FBL` | 106 |
| `LIVE_STAND_BY` | 62 |
| `FRONT_PAGE_LIVE` | 31 |
| `FRONT_PAGE_LIVE_STAND_BY` | 30 |
| `TOPIC_SHOP` | 25 |
| `VIDEO_BL` | 20 |
| `TOPIC_CONTENT_STAND_BY` | 20 |
| `VIDEO_FBL_NO_SKU` | 18 |

## bizId 使用频次（Top 15）

| bizId | 使用次数 |
|-------|---------|
| `10000010` | 31 |
| `60000000` | 22 |
| `20000007` | 21 |
| `40000002` | 21 |
| `30000000` | 20 |
| `10000003` | 18 |
| `60000001` | 18 |
| `40000006` | 16 |
| `11000000` | 16 |
| `20000004` | 13 |
| `10000037` | 13 |
| `10000002` | 11 |
| `20000001` | 11 |
| `10000011` | 10 |
| `20000020` | 10 |

## 排查使用方式

### 从 bizId 反查 BPC

要查 bizId=10000010 的 casLog，先用脚本筛选出该 bizId 对应的 BPC：

```
bizId=10000010 → [BPC-20230810-0001, BPC-20230831-0001, BPC-20240710-0100, ...]
```

然后用这些 BPC 的 activityId 去 casLog 查接入层日志。

### 从 activityId 查 bizId

```bash
# 用 python 查
python3 -c "
import json
with open('bpc_cct_config') as f:
    config = json.load(f)
bpc = config['BPC-20230810-0001']
for cct in bpc['ccts']:
    print(f'{cct[\"id\"]}: bizId={cct[\"bizId\"]}')
"
```

## 更新记录

| 日期 | 更新内容 |
|------|---------|
| 2026-06-01 | 初始文档，基于 bpc_cct_config 提取 |
