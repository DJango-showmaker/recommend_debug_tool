---
name: search-rec-config
description: >
  召回层配置排查：召回异常(为空/重复)、曝光去重失效、DUCC配置溯源。
  当用户提到召回配置、DUCC、召回为空、曝光去重、重复推荐时触发。
---

# 召回配置排查 + 曝光去重

## 问题1: 某路召回配置异常

**召回为空/数量异常时，溯源到 DUCC 配置。**

### 排查链路

```
recallLog 异常
  → algoTraceLog 找 recall_channel/roadGroupName
    → DUCC anyflow.graph.global.list 找 DAG
      → DAG 节点 option → DUCC 配置 key
        → ducc_config_loader.py 拉取配置
```

### 步骤

```bash
# 1. 从 anyflow.graph.global.list 找 DAG
python scripts/ducc_config_loader.py --profile mainpage_prod --search "anyflow.graph.global.list"

# 2. 拉取 DAG 配置找节点 option
python scripts/ducc_config_loader.py --profile mainpage_prod --search "<dag_key>"

# 3. 拉取节点详细配置
python scripts/ducc_config_loader.py --profile mainpage_prod --search "<option_key>"
```

### 召回节点关键配置

| 字段 | 说明 |
|------|------|
| `dataSource` | JimDB 集群 |
| `keyPattern` | 召回 key 模板 |
| `valuePattern` | 返回字段映射 |
| `matchCount` | 最大返回数 |
| `timeout` | 超时 ms |
| `recallSortStrategy` | rank/random/index |

## 问题2: 曝光去重失效

**为什么推荐重复内容？**

### 查 recallLog 的 filter 字段

```bash
curl .../recallLog -d '{"requestId":"{requestId}","bizId":"{bizId}","pin":"{pin}"}'
```

关注 filter 相关字段: `navi_filter_user_history_*`, `filters_ROAM_*`

### 去重分析

| 现象 | 根因 |
|------|------|
| 重复 itemId **在** filter 中 | filter 未传递到召回，检查 merger |
| 重复 itemId **不在** filter 中 | 曝光未记录，检查 jimKey/时间窗口 |

## DUCC 环境

| profile | 说明 | 配置数 |
|--------|------|--------|
| `pre` | 预发 | 618 |
| `mainpage_prod` | 主页生产 | 321 |
| `video_prod` | 视频生产 | 164 |
| `live_channel_prod` | 直播频道 | 53 |
| `dianping_prod` | 点评 | 166 |

参考: `scripts/ducc_config_loader.py`, `references/recall_basic_engine.md`
