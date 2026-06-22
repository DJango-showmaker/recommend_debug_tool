---
name: debug_experter
description: > 
              当用户需要排查搜索推荐系统中的badcase问题,定位问题出现的服务阶段和原因，
              或需要从截图、requestId/itemId、召回配置/DUCC、曝光去重、SKU/Item特征等入口排查时使用此skill。
---

# 搜索推荐系统Badcase排查Skill

## 描述
排查搜索推荐系统中的badcase问题,定位问题出现的服务阶段和原因。

## 追问规则
- 不要把 `clarify` 当成默认起手式。只有缺失的信息会阻断下一步定位动作时，才使用 `clarify`。
- 当用户只给了模糊现象时，先做一层不依赖补充信息的公共判断或入口归类；不要什么情况都先追问。
- 严禁先输出“请复制模板填写”“请按以下 1/2/3/4 提供信息”这类纯文本收集表单；这些内容必须通过 `clarify` 交互组件来承载。
- 当用户提供的信息不足以继续排查时，可以主动追问，但只问当前最小必要字段，不要为了“信息更完整”而额外追问。
- 优先追问最影响下一步动作的字段，例如：`requestId`、`traceId`、`itemId`、截图。`pin`、时间范围、场景等只有当前步骤明确依赖时再问。
- 默认优先使用 `clarify` 的 `choices` 模式，不要一上来发开放式大段清单。
- 一次只问一个最关键的问题。拿到答案后继续排查，避免连续抛出大量问题让用户负担过重。
- 每次 `clarify` 最多给 2-4 个选项，选项应当是“我现在手里有什么”或“我要排查哪一类问题”这种用户容易秒选的短句。
- 不要把多个问题拼成一个 checklist 让用户一次性回答；应拆成多个串行问题，例如先问“你现在手里有什么”，下一轮再问“具体是哪个 requestId/traceId”。
- 只有在确实无法离散成选项时，才使用开放式 `clarify`；例如让用户粘贴 `requestId`、补充截图说明、输入 itemId。
- 当使用开放式 `clarify` 时，也只允许问一个字段，不要在一个问题里同时索要 5-7 项信息。
- 只有在低风险且不影响结论的情况下才自行做默认假设；否则应先追问再继续。

## 何时不该追问

- 用户只是说“推荐结果不对”“排序怪”“像是重复了”这类泛化现象时，不要立刻追问一轮。先按经验把问题归到“重复 / 漏召回 / 排序异常 / 脏结果”中的一个或几个方向。
- 如果当前还能先给出排查方向、判断思路或下一步需要什么证据，就先继续，不要为了补全表单而打断用户。
- 不要为了收集 `pin + 时间范围 + 场景 + requestId + itemId + 截图` 这种“完整排查包”而连续触发追问。

## 最小必要信息原则

- 查全链路日志：优先只要 `requestId` 或 `traceId`
- 从截图反查请求：优先只要截图
- 验证某个 item 为什么没出/不该出：优先只要 `itemId/skuId`
- 只有当以上锚点都没有，且无法继续时，才追问时间范围或场景
- `pin` 不是默认必问项；只有当前步骤明确依赖用户维度日志时再问

## 禁止行为

- 不要在 `clarify` 可用时，用普通文本模拟交互组件。
- 不要先给“标准模板”再等用户粘贴。
- 不要在同一条 assistant 文本里同时做三件事：解释流程、列一堆必填项、承诺后续步骤。
- 如果你发现自己准备输出的是“请提供以下信息：1) ... 2) ... 3) ...”，应立即改为一次 `clarify`。

## 推荐追问模板

- 第一问只在“没有可执行锚点”时问入口，不问长清单：
  - `question`: `你现在手里最方便提供哪类信息？`
  - `choices`: `["requestId / traceId", "异常 itemId / skuId", "问题截图", "只有现象描述"]`
- 如果用户选了 `requestId / traceId`，第二问再单独问：
  - `question`: `把 requestId 或 traceId 发我一个即可`
  - 不带 `choices`
- 如果用户选了 `只有现象描述`，第二问可问：
  - `question`: `这次更像哪一类问题？`
  - `choices`: `["重复推荐", "该出的没出", "排序靠前不合理", "出现了不该出现的 item"]`

## 现象类问题默认做法

- 用户只说“结果不对”：先自行归类问题方向，不要立即追问
- 用户只说“重复推荐”：先默认走去重 / 曝光过滤方向，不要立即追问 `pin`
- 用户只说“没出某类内容”：先默认走召回 / 排序方向，不要立即追问时间范围

## 触发条件
当用户遇到以下问题时使用此skill:
- **问题1**: 有问题itemid是在哪个阶段出现的?(接入层/merger/召回层)
- **问题3**: 一段时间内为什么推荐重复的结果?(曝光去重失效)

## 子Skill路由
本文件保留总入口和历史排查说明；命中专项问题时优先路由到子skill执行，避免在根skill重复维护细节。

| 场景 | 优先使用 |
|------|----------|
| 搜索推荐badcase泛化入口、召回/排序问题不明确 | `skills/search-rec-debugger/SKILL.md` |
| requestId、traceId、itemId定位、全链路、详情日志、stageResult | `skills/search-rec-trace/SKILL.md` |
| 手机截图、无requestId、需要从截图定位请求 | `skills/search-rec-screenshot/SKILL.md` |
| SKU/Item特征、类目、标题、field_id查询 | `skills/search-rec-feature/SKILL.md` |
| 召回配置、DUCC、召回为空/重复、曝光去重、filter/jimKey | `skills/search-rec-config/SKILL.md` |

## 系统架构

### 服务调用链路
```
接入层(content_access_service) → merger(算法策略层) → recall-basic-engine(召回服务)
```

### 日志存储
推荐链路日志存储在4个Elasticsearch索引中:
- `content_rec_access_log`: 接入服务日志(72分片)
- `content_rec_algo_log`: merger算法日志(72分片)
- `content_rec_algo_debug_log`: merger调试日志(72分片)
- `content_pv_log`: 召回服务日志(128分片)

## 排查流程

### 问题1: 有问题itemid是在哪个阶段出现的?

> 专项排查优先使用 `skills/search-rec-trace/SKILL.md`；本节仅保留历史流程说明。

#### 排查目标
通过trace_id/requestId串联全链路日志,定位有问题itemid首次出现的服务阶段。

#### 排查步骤

**步骤1**: 获取问题信息
- 有问题itemid
- 用户pin(可选)
- requestId或trace_id(如有)

**步骤2**: 查询接入层日志(`/casLog`)
```bash
# 通过requestId查询
curl -X POST http://{datacenter_domain}/api/datacenter/casLog \
  -H "Content-Type: application/json" \
  -d '{
    "pre_state": "出入参",
    "requestId": "{requestId}",
    "size": 10000
  }'
```

检查response中是否包含有问题itemid:
- 如果**包含**: 说明itemid已从算法层返回,需要检查merger和recall层
- 如果不**包含**: 说明接入层未返回,问题可能在过滤环节

**步骤3**: 查询merger算法日志(`/algoTraceLog`)
```bash
# 通过requestId + bizId查询（必须带bizId）
curl -X POST http://{datacenter_domain}/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{
    "requestId": "{requestId}",
    "bizId": "{bizId}",
    "size": 1
  }'
```

**重要**: 
- 查询 algoTraceLog 时必须带上 `bizId` 参数
- 大接口 bizId = `40000006`（直播-大接口直播间+sku）
- 其他场景 bizId 参考 `bizIdOptions` 映射表

**algoTraceLog 结果结构**:
查询结果预期只有一条记录，位于 `resultList[0]`。

**顶层字段**:
- `app`: 应用名称（如 `ai-merge-engine-live`）
- `request`: 请求参数（JSON字符串）
- `response`: 响应结果
- `bizId`, `pin`, `requestId`: 请求标识
- `reqCostTime`: 请求耗时（毫秒）
- `timestamp`: 时间戳（毫秒）
- `env`, `system`, `group`, `uuid`, `dt`, `logId`, `request_id`, `searchQuery`, `dataVersion`, `dataType`

**response 字段结构**:
- `itemId`: 推荐 item ID 列表（数组）
- `score`: 对应 item 的排序分数（数组）
- `itemAttr`: 每个 item 的详细属性（数组，与 itemId 一一对应）
- 其他: `productWord`, `poolIds`, `deliverMode`, `imgUrl`, `vid`, `vspu`, `spuId`, `cate1Id/2Id/3Id`, `pv_ctr`, `pv_cvr`, `pv_ecpm`, `pv_gmv`, `origin_score`, `itemExt`, `newProductWord`, `skuId`

**itemAttr 每个 item 的关键字段**:
- `id`: item ID
- `author_id`: 作者 ID
- `recall_channel`: 召回渠道（如 `ICF`, `SKU`, `hot` 等）
- `recallScore`: 召回分数
- `score`: 最终排序分数
- `poolId`: 池 ID
- `roadGroupName`: 召回路名称（如 `ICF_i2l_offline_core`）
- `itemType`: item 类型
- `type`: 类型
- `extData`: 扩展数据（JSON字符串）
- `rankerScore`: 排序器分数
- `modelScore`: 模型分数
- `status`: 状态
- `live_*` 系列字段：直播间相关特征

### 详情日志查询

> 详情日志、stageResult、重排、用户画像查询优先使用 `skills/search-rec-trace/SKILL.md`。

Trace 日志分为两类：
- **请求 Trace Log**：使用 `requestId` 查询（如上）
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

**查询示例**:
```bash
# 查询 reRankerDetail
curl -X POST http://{datacenter_domain}/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{"requestKey": "{bizId}-{requestId}-reRankerDetail", "size": 1}'

# 查询 userProfile
curl -X POST http://{datacenter_domain}/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{"requestKey": "{bizId}-{requestId}-userProfile", "size": 1}'

# 查询 stageScoreInfo 和 stageSkuInfo（合并为 stageResultInfo）
curl -X POST http://{datacenter_domain}/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{"requestKey": "{bizId}-{requestId}-stageScoreInfo", "size": 1}'
curl -X POST http://{datacenter_domain}/api/datacenter/algoTraceLog \
  -H "Content-Type: application/json" \
  -d '{"requestKey": "{bizId}-{requestId}-stageSkuInfo", "size": 1}'
```

**stageResultInfo 结构**: 将 stageScoreInfo 和 stageSkuInfo 的字段合并为 25 个字段数组（9个分数 + 16个SKU），详见 `references/stage_logs_format.md`。

**完整详情格式文档**: 详见 `references/detail_logs_index.md`

检查response.itemAttr中是否包含有问题itemid:
- 如果**包含**: 记录该item的recall_channel(召回渠道)、roadGroupName(召回路名称)
- 如果不**包含**: 说明merger层未召回,问题可能在recall层之前

**步骤4**: 查询召回层日志(`/recallLog`)
```bash
# 通过requestId查询
curl -X POST http://{datacenter_domain}/api/datacenter/recallLog \
  -H "Content-Type: application/json" \
  -d '{
    "bizId": "",
    "pin": "{pin}",
    "requestId": "{requestId}",
    "traceId": ""
  }'
```

检查recall_result中是否包含有问题itemid:
- 如果**包含**: 说明召回层已召回该item
- 如果不**包含**: 说明该item不是通过召回层产生,可能是上游传入

**步骤5**: 查询merger调试日志(`/algoDebugLog`)(可选)
```bash
# 通过requestId查询详细日志
curl -X POST http://{datacenter_domain}/api/datacenter/algoDebugLog \
  -H "Content-Type: application/json" \
  -d '{
    "requestId": "{requestId}",
    "size": 10000,
    "traceId": ""
  }'
```

查看logText中是否有相关错误或警告信息。

#### 定位结论

根据查询结果,得出itemid首次出现的阶段:

| 接入层 | merger层 | recall层 | 问题定位 |
|--------|----------|----------|----------|
| 包含 | 包含 | 包含 | 召回层召回,需检查召回策略 |
| 包含 | 包含 | 不包含 | 非召回产生,检查上游传入 |
| 包含 | 不包含 | - | merger层问题,检查算法配置 |
| 不包含 | - | - | 接入层过滤,检查过滤规则 |

---

### 问题3: 一段时间内为什么推荐重复的结果?

> 重复推荐、曝光去重、filter/jimKey和DUCC配置排查优先使用 `skills/search-rec-config/SKILL.md`；必要时再结合 `skills/search-rec-trace/SKILL.md` 串链路。

#### 排查目标
检查曝光去重机制是否生效,定位重复推荐的原因。

#### 排查步骤

**步骤1**: 获取问题信息
- 重复的itemid列表
- 用户pin
- 时间范围(可选)

**步骤2**: 查询召回层日志(`/recallLog`)
```bash
curl -X POST http://{datacenter_domain}/api/datacenter/recallLog \
  -H "Content-Type: application/json" \
  -d '{
    "bizId": "",
    "pin": "{pin}",
    "requestId": "",
    "traceId": ""
  }'
```

**步骤3**: 检查曝光去重filter字段

在返回结果中查找带`filter`字样的key:

```json
{
  "navi_filter_user_history_7_days_expo": ["10196594532391"],
  "filters_ROAM_navi_fake_expo": [],
  "filters_ROAM_down_page_expo": ["1125177218"],
  "filters_ROAM_realshow_expo": ["1175742855"]
}
```

**常见filter字段**:
- `navi_filter_user_history_7_days_expo`: 7天曝光过滤列表
- `filters_ROAM_navi_fake_expo`: 导航假曝光过滤
- `filters_ROAM_down_page_expo`: 下拉页曝光过滤
- `filters_ROAM_realshow_expo`: 真实展示曝光过滤

**步骤4**: 分析去重失效原因

**情况1**: 重复itemid在filter列表中
- **原因**: 去重机制正常,但filter未正确传递到召回结果过滤
- **排查**: 检查merger层是否正确应用了filter

**情况2**: 重复itemid不在filter列表中
- **原因**: 曝光数据未正确记录到filter
- **排查**: 
  1. 检查用户曝光日志是否正常上报
  2. 检查jimKey配置是否正确
  3. 检查filter时间窗口设置

**步骤5**: 检查filter的jimKey配置

每个filter字段都有对应的jimKey:
```json
{
  "navi_filter_user_history_7_days_expo jimKey": "navi_filter_material_type_4_..._history_6_days_expo",
  "filters_ROAM_navi_fake_expo jimKey": "filter_..._LIVE_BOTTOM_BANNER_2_expo_0"
}
```

jimKey格式说明:
- 包含设备uuid
- 包含业务场景标识
- 包含时间窗口信息(如6_days、7_days)

## 接口参考

### 基础数据查询接口
- `/item`: 查询Item信息(作者ID、时间戳、作者名称)
- `/user`: 查询用户信息(使用pin参数)
- `/sku`: 查询SKU信息(标题、品牌、类目、价格,返回包含coverUrl)
- `/item_author`: 查询Item作者信息(使用item_id和author_id)
- `/item_sku`: 查询Item-SKU关联关系(简化版参数)

### 日志查询接口
- `/casLog`: 查询接入服务日志
- `/algoTraceLog`: 查询算法Trace日志
- `/algoDebugLog`: 查询算法Debug日志
- `/recallLog`: 查询召回日志

### 接口调用通用参数
```json
{
  "client_id": "recall-engine-forcontent",
  "pos_id": 1329385
}
```

### 特征视图查询
**重要**: 所有接口统一使用 `use_client=true` 和 `field_id` 方式查询

**标准查询模式**:
```json
{
  "client_id": "recall-engine-forcontent",
  "pos_id": 1329385,
  "item_id": ["id1", "id2"],
  "use_client": true,
  "field_id": [
    {"feature_name": "feature_name_1", "field_id": 7},
    {"feature_name": "feature_name_2", "field_id": 21}
  ]
}
```

**field_id参数说明**:
- `feature_name`: 特征英文名称(必须与特征定义一致)
- `field_id`: 特征ID(整数)

**示例 - 查询SKU特征**:
```json
{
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
}
```

**示例 - 查询直播间特征**:
```json
{
  "client_id": "recall-engine-forcontent",
  "pos_id": 1329385,
  "item_id": [45555901],
  "use_client": true,
  "field_id": [
    {"feature_name": "real_live_title_v3", "field_id": 32362}
  ]
}
```

## 排查工具

### 查询接口域名
DataCenter HTTP服务提供统一的查询接口:
- **域名**: `http://content.debugtest.info.jd.local:80/api/datacenter/`

### 全链路追踪
通过trace_id或requestId可以串联查询:
1. 接入层: content_rec_access_log (trace_id, requestId)
2. 算法层: content_rec_algo_log (traceId, requestId)
3. 召回层: content_pv_log (trace_id, request_id)

## 接口调用示例

### 查询SKU信息
```bash
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/sku \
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

### 查询Item信息
```bash
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/item \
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

### 查询用户信息
```bash
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/user \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "pin": "jd_5d4435e1332b1",
    "use_client": true,
    "field_id": [
      {"feature_name": "user_feature_1", "field_id": 100},
      {"feature_name": "user_feature_2", "field_id": 101}
    ]
  }'
```

### 查询Item-SKU关联
```bash
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/item_sku \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "item_id": [45555901],
    "sku_id": [10074748207269],
    "use_client": true,
    "field_id": [
      {"feature_name": "sku_title", "field_id": 7},
      {"feature_name": "price", "field_id": 27}
    ]
  }'
```

### 查询Item作者信息
```bash
curl -X POST http://content.debugtest.info.jd.local:80/api/datacenter/item_author \
  -H "Content-Type: application/json" \
  -d '{
    "item_id": [45555901],
    "author_id": [27315352]
  }'
```

## 注意事项
1. 所有时间戳均为毫秒级
2. requestId在全链路中保持一致
3. trace_id格式可能因服务不同而略有差异
4. 接口返回的JSON字符串需要二次解析
5. 查询特征时,如果找不到需要的特征,请提供feature_name和field_id

## 特征查询指南

> SKU/Item特征查询优先使用 `skills/search-rec-feature/SKILL.md`，并先查CSV或参考文档确认 `feature_name` 和 `field_id`。

### 特征文件位置
- **Item特征**: `./content_feature_data.csv` (2918个特征)
- **User特征**: `./content_feature_user_data.csv` (1425个特征)

### 使用查询工具

```bash
# 搜索特征(支持中文名、英文名、featureId)
./debug_experter/scripts/search_features.sh search 关键词 [item|user]

# 示例: 搜索直播间相关特征
./debug_experter/scripts/search_features.sh search 直播间

# 示例: 搜索SKU相关特征(仅item)
./debug_experter/scripts/search_features.sh search sku item

# 示例: 搜索特定feature_name
./debug_experter/scripts/search_features.sh search live_final_score item
```

### 按实体类型查询

```bash
# 列出所有实体类型
./debug_experter/scripts/search_features.sh list_types

# 查询某个实体的所有特征
./debug_experter/scripts/search_features.sh entity 直播
./debug_experter/scripts/search_features.sh entity 视频 item
./debug_experter/scripts/search_features.sh entity 用户 user
```

### 常见实体类型
- **Item特征**: 直播、视频、主播、SKU、商品、挂件素材等
- **User特征**: 用户

### 找不到特征怎么办?

如果你在特征文件中找不到需要的特征,**直接让用户提供以下信息**:

```
feature_name: xxx
field_id: xxx
```

**示例**:
```
feature_name: live_final_score
field_id: 79048
```

---

## 特征查询实战经验

### 特征查询工具

使用`search_features.sh`脚本快速查找特征:

```bash
# 搜索特征(支持中文名、英文名、featureId)
./debug_experter/scripts/search_features.sh search 关键词 [item|user]

# 示例: 搜索直播间相关特征
./debug_experter/scripts/search_features.sh search 直播间

# 示例: 搜索SKU相关特征(仅item)
./debug_experter/scripts/search_features.sh search sku item

# 按实体类型查询
./debug_experter/scripts/search_features.sh entity 直播
./debug_experter/scripts/search_features.sh list_types
```

### 常见特征field_id速查表

**直播间特征**:
| 特征中文名 | feature_name | field_id | 说明 |
|----------|--------------|----------|------|
| 直播间标题 | real_live_title_v3 | 32362 | 直播间完整标题 |
| 直播间状态 | status | 22317 | 0-未开始,1-准备中,2-直播中,3-已结束 |
| 直播观看pv | hp_live_view_pv_1d | 64982 | 需要权限 |
| 直播间累计观看人数 | live_spectator_num | 23009 | 累计观看UV |

**SKU特征**:
| 特征中文名 | feature_name | field_id | 说明 |
|----------|--------------|----------|------|
| SKU标题 | sku_title | 7 | 商品名称 |
| 品牌 | brand | 21 | 品牌名称 |
| 类目 | category | 26 | 三级类目 |
| 价格 | price | 27 | 商品价格 |

**注意**: SKU的cid1/cid2/cid3特征field_id需要业务方提供

### 特征查询注意事项

1. **feature_name必须使用注册全名**
   - ✅ 正确: `real_live_title_v3`
   - ❌ 错误: `live_title` (简称)

2. **必须设置use_client: true**
   - 所有接口统一使用此参数

3. **权限问题**
   - 某些field_id可能没有访问权限
   - 错误信息: `unauthorized fieldId was called`
   - 解决: 联系数据团队申请权限或使用其他特征

4. **查询返回空**
   - 可能原因: item不存在、特征数据未更新、直播间已结束
   - 解决: 确认item_id有效性,或查询其他特征

---

## 接口调用最佳实践

### 标准请求格式

```json
{
  "client_id": "recall-engine-forcontent",
  "pos_id": 1329385,
  "item_id": [id1, id2],
  "use_client": true,
  "field_id": [
    {"feature_name": "feature_name_1", "field_id": 123},
    {"feature_name": "feature_name_2", "field_id": 456}
  ]
}
```

### 常见错误及解决方案

**错误1**: 500 Internal Server Error
- **原因**: 参数格式错误或field_id不存在
- **解决**: 检查JSON格式,确认field_id有效

**错误2**: unauthorized fieldId was called
- **原因**: 该field_id没有访问权限
- **解决**: 使用其他有权限的特征,或申请权限

**错误3**: 查询返回空 {}
- **原因**: item不存在或特征数据缺失
- **解决**: 验证item_id,查询其他特征

### 特殊接口

**/item_author接口** (不使用use_client和field_id):
```json
{
  "item_id": [45555901],
  "author_id": [27315352]
}
```

---

## 实际查询案例

### 案例1: 查询直播间标题

**需求**: 查询直播间45555901的标题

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

**结果**:
```json
{
    "45555901": {
        "32362": "Apple全线产品直播间超值购"
    }
}
```

### 案例2: 查询直播间状态

**需求**: 查询直播间45966849的状态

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

**结果**:
```json
{
    "45966849": {
        "22317": 3
    }
}
```

**说明**: 状态3表示直播间已结束

### 案例3: 批量查询SKU特征

**需求**: 查询SKU的标题、品牌、类目、价格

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

## FAQ

### Q1: 查询返回空怎么办?
**A**: 
1. 确认item_id是否存在
2. 确认field_id是否正确
3. 尝试查询其他特征验证item是否有效
4. 直播间可能已结束,数据已归档

### Q2: 提示unauthorized fieldId怎么办?
**A**:
1. 该field_id没有访问权限
2. 使用其他有权限的特征
3. 联系数据团队申请权限

### Q3: 找不到想要的特征怎么办?
**A**:
1. 使用search_features.sh搜索相关关键词
2. 尝试不同的关键词(中文/英文)
3. 直接让用户提供feature_name和field_id

### Q4: 如何确认item_id是否有效?
**A**:
1. 查询基础特征(如标题、状态)
2. 如果能查到数据,说明item有效
3. 如果所有特征都返回空,item可能无效

### Q5: 500错误如何处理?
**A**:
1. 检查JSON格式是否正确
2. 确认field_id是整数类型
3. 确认feature_name拼写正确
4. 联系服务运维检查服务状态
