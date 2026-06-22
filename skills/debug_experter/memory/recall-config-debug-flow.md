---
name: recall-config-debug-flow
description: 召回配置排查流程 — 从recallLog异常到DUCC配置定位
metadata:
  type: reference
---

## 触发条件

recallLog 中 `recall_result` 出现：
- **曝光重复的 itemId** → 去重失效 → 查 merge/filter 配置
- **某路召回结果为 0** → 配置问题 → 查该路召唤的 DUCC 配置

## 排查链路

```
recallLog 异常
  → 识别问题 recall_channel / matchName
    → 查 anyflow.graph.global.list 找到对应 DAG
      → 找到对应节点的 option (DUCC config key)
        → ducc_config_loader.py 拉取节点配置
          → 分析 keyPattern/valuePattern/matchCount/timeout 等参数
```

## 具体步骤

### Step 1: 从 recallLog 识别召回路

algoTraceLog response.itemAttr 中：
- `recall_channel` — 对应 matchName
- `roadGroupName` — 对应 DAG 节点名

### Step 2: 从 anyflow.graph.global.list 找 DAG

```bash
python ducc_config_loader.py --profile mainpage_prod --search "anyflow.graph.global.list"
# 找到 roadGroupName 对应的 ducc://key
```

### Step 3: 拉取 DAG 配置 → 找到节点 option

```bash
python ducc_config_loader.py --profile mainpage_prod --search "<ducc_key>"
# 找到节点的 option 字段，即该节点的配置 key
```

### Step 4: 拉取节点详细配置

```bash
python ducc_config_loader.py --profile mainpage_prod --search "<node_option_key>"
```

## 常见异常与排查方向

| 异常现象 | 排查配置 | 关键字段 |
|---------|---------|---------|
| 某路召回为空 | 节点配置 | keyPattern 是否正确、dataSource 是否可达 |
| 召回量不足 | 节点配置 | matchCount、timeout 是否过小 |
| 重复曝光 | merge 配置 | dedupKeys、distinctDimension |
| 排序异常 | merge 配置 | mergeMode、recallSortStrategy |

## 关键 DUCC 配置字段

### 召回节点 (KKVScanProcessor / KKVScanProcessor)

| 字段 | 说明 |
|------|------|
| `dataSource` | JimDB 集群信息 |
| `keyPattern` | 召回 key 模板，`{pool_id}` `{brTriggerId}` 为变量 |
| `valuePattern` | 返回值映射：`brItemId:字段名,brSubItemId,...;` |
| `matchCount` | 最大返回数 |
| `timeout` | 超时 ms |
| `batchSize` | 批量查询大小 |
| `recallSortStrategy` | 排序策略：rank/random/index |

### Merge 节点 (MainPageLiveSkuMergeProcessor)

| 字段 | 说明 |
|------|------|
| `dedupKeys` | 去重维度 |
| `mergeTopN` | 最终截断数 |
| `mergeMode` | 合并模式 |
| `distinctDimension` | 去重维度 |
