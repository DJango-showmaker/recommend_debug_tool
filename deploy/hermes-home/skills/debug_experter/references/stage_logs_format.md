# stageResultInfo 日志格式

## 查询参数

查询 stageResultInfo 需要分别查询 stageScoreInfo 和 stageSkuInfo，然后合并结果。

### 查询 stageScoreInfo
```json
{
  "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-stageScoreInfo",
  "size": 1
}
```

### 查询 stageSkuInfo
```json
{
  "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-stageSkuInfo",
  "size": 1
}
```

## stageResultInfo 结构

将 stageScoreInfo 和 stageSkuInfo 的字段合并到一个对象中，共 25 个字段数组：

### 顶层字段 (8个)

| 字段 | 类型 | 说明 |
|------|------|------|
| app | string | 应用名称 |
| system | string | 系统名称 |
| requestKey | string | 请求Key |
| requestId | string | 请求ID |
| env | string | 环境 |
| group | string | 分组 |
| timestamp | number | 时间戳 |
| stageResultInfo | object | 阶段结果信息（合并后） |

### stageResultInfo 字段（25个字段数组，长度与 item 数量一致）

**分数相关（9个）**:

| 字段 | 类型 | 说明 |
|------|------|------|
| rankDetail | array | 排序详情数组，每个元素为分数数组 |
| reRankerScore | array | 重排分数数组 |
| scoreNameList | array | 分数名称列表（11个） |
| recallPoolId | array | 召回池ID数组 |
| rankerScore | array | 排序器分数数组 |
| recallScore | array | 召回分数数组 |
| recallWeight | array | 召回权重数组 |
| roadGroupName | array | 召回路名称数组 |
| scoreDetail | array | 分数详情数组，每个元素为分数数组 |

**SKU 相关（16个）**:

| 字段 | 说明 |
|------|------|
| itemId | item ID |
| skuId | SKU ID |
| skuMainSkuId | 主SKU ID |
| skuSpuId | SPU ID |
| skuPid | 产品ID |
| skuCid1 | 一级类目 |
| skuCid2 | 二级类目 |
| skuCid3 | 三级类目 |
| skuMainBrandId | 主品牌ID |
| skuVid | 视频ID |
| skuType | SKU类型 |
| skuWeight | SKU权重 |
| skuProductWord | 产品词 |
| skuNewProductWord | 新产品词 |
| skuImgUrl | 图片URL |
| shopId | 店铺ID |

### 示例

```json
{
  "hitCount": 1,
  "resultList": [{
    "app": "ai-merge-engine-live",
    "system": "ai-recall-engine",
    "stageResultInfo": {
      "rankDetail": [[null,null,185,134,...], ...],
      "reRankerScore": ["", ...],
      "scoreNameList": ["is_c3_deweight", ...],
      "recallPoolId": ["1501", ...],
      "rankerScore": [0.4137, ...],
      "recallScore": [600, ...],
      "recallWeight": [0, ...],
      "roadGroupName": ["sid_score_merge_i2i_high", ...],
      "scoreDetail": [[0,0.05,0,0,1,...], ...],
      "itemId": ["45521873_100234434475", ...],
      "skuId": ["100234434475", ...],
      "skuMainSkuId": [100312844252, ...],
      "skuCid1": [9987, ...],
      "skuCid2": [653, ...],
      "skuCid3": [655, ...],
      "skuImgUrl": ["jfs/t1/...", ...]
    },
    "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-stageScoreInfo",
    "requestId": "25c94dcf-7e14-4d98-a268-9f3e8f13a303"
  }]
}
```
