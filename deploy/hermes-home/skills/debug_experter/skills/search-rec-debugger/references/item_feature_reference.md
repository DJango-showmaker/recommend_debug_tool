# Item（直播/视频）特征参考

## 数据源

`../content_feature_data.csv`

## 概况

| 指标 | 值 |
|------|-----|
| 特征总数 | 2917 |
| 数据来源 | 200 个 |
| featureId 范围 | 4355 ~ 79048 |

## 实体类型分布

| 实体类型 | 特征数 |
|---------|--------|
| 视频 | 901 |
| 直播 | 563 |
| 商品 | 395 |
| 主播 | 315 |
| 挂件素材 | 155 |
| 品牌 | 131 |
| 店铺 | 126 |
| 三级品类 | 125 |
| 商品评价 | 65 |
| 其他 | 141 |

## 常用特征速查

### 直播间

| 特征 | featureEnName | field_id |
|------|-------------|----------|
| 直播间标题 | real_live_title_v3 | 32362 |
| 直播间状态 | status | 22317 |
| 直播间融合得分 | live_final_score | 79048 |
| 直播间后验数据分 | live_posterior_raw | 79047 |
| 累计观看人数 | live_spectator_num | 23009 |

### 视频

| 特征 | featureEnName | field_id |
|------|-------------|----------|
| 视频标题 | video_title | （待查） |
| 视频时长 | video_duration | （待查） |
| 作者ID | author_id | 122 |
| 时间戳 | timestamp | 133 |

## 查询方式

使用 `/item` 接口（item_id 是直播/视频的内容 ID）：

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

## 特征搜索

**先 grep CSV 再调 API：**

```bash
grep "关键词" ../../../content_feature_data.csv

# 按实体类型过滤
grep ",直播," ../../../content_feature_data.csv | grep "标题"
grep ",视频," ../../../content_feature_data.csv | grep "标题"
```
