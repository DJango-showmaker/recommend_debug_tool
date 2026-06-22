# userProfile 日志格式

## 查询参数

```json
{
  "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-userProfile",
  "size": 1
}
```

**requestKey 格式**: `{bizId}-{requestId}-userProfile`

## 返回结构

查询结果位于 `resultList[0]`，结构如下：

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
| userFeatureMap | object | 用户特征映射 |

### userFeatureMap 结构

userFeatureMap 是对象，包含约 20 个用户特征键，值均为 string 类型：

| 特征名 | 说明 | 示例值 |
|--------|------|--------|
| live_slice_intimacy | 直播切片亲密度 | "1" |
| stm_user_type | 用户类型 | "商品型" |
| live_online_intimacy | 在线直播亲密度 | "0" |
| user_order_sku_3d_seq | 3天订单SKU序列 | "[100174053575]" |
| user_author_profile | 用户主播画像 | "27422353:0.5000;24442854:0.4524;..." |
| activity_type_60d | 60天活动类型 | |
| user_seq | 用户序列 | |
| algInfoMap | 算法信息 | |
| user_segment | 用户分群 | |
| activity_type_30d | 30天活动类型 | |
| extMap | 扩展映射 | |
| user_home_level | 用户等级 | |
| predictive_sex | 预测性别 | |
| user_author_profile_map | 用户主播画像映射 | |
| extData | 扩展数据 | |
| is_inner_jd_pin | 是否内部JD pin | |
| id | 用户ID | |
| sku_seq | SKU序列 | |
| user_home_level_v2 | 用户等级v2 | |
| adaptive_degrade_score | 自适应降级分数 | |

### 示例

```json
{
  "hitCount": 1,
  "resultList": [{
    "app": "ai-merge-engine-live",
    "system": "ai-recall-engine",
    "requestKey": "40000006-25c94dcf-7e14-4d98-a268-9f3e8f13a303-userProfile",
    "requestId": "25c94dcf-7e14-4d98-a268-9f3e8f13a303",
    "env": "prod",
    "group": "ai-merge-engine-live",
    "timestamp": 1780311413507,
    "userFeatureMap": {
      "live_slice_intimacy": "1",
      "stm_user_type": "商品型",
      "live_online_intimacy": "0",
      "user_order_sku_3d_seq": "[100174053575]",
      "user_author_profile": "27422353:0.5000;24442854:0.4524;141832:0.0900;..."
    }
  }]
}
```
