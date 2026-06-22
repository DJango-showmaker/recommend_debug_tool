# 公域SKU特征参考

## 数据源

`public_sku_feature_data.csv`

## 概况

| 指标 | 值 |
|------|-----|
| 特征总数 | 230 |
| 实体类型 | 全部为商品 |
| 数据来源 | 60 个 |
| featureId 范围 | 247 ~ 78820 |

## 常用特征速查

### 类目体系（cid1/cid2/cid3）

| 特征 | featureEnName | field_id | 权限 |
|------|-------------|----------|------|
| 一级品类 | cid1 | 20029 | ✅ |
| 二级品类 | cid2 | 20030 | ✅ |
| 三级品类 | cid3 | 20031 | ✅ |
| 一级品类名称 | cid1_name | 21332 | ❌ 无权限 |
| 二级品类名称 | cid2_name | 21333 | ❌ 无权限 |
| 三级品类名称 | cid3_name | 21334 | ❌ 无权限 |

### 类目运营体系

| 特征 | featureEnName | field_id |
|------|-------------|----------|
| 类目运营1级部门编号 | oper_dept_id_1_new | 64223 |
| 类目运营2级部门编号 | oper_dept_id_2_new | 64224 |
| 类目运营3级部门编号 | oper_dept_id_3_new | 64225 |
| 类目运营事业部编号 | oper_bu_id_new | 26588 |

### 基础信息

| 特征 | featureEnName | field_id | 说明 |
|------|-------------|----------|------|
| SKU标题 | sku_title | 7 | 不在公域CSV中 |
| 品牌 | brand | 21 | 不在公域CSV中 |
| 类目 | category | 26 | 不在公域CSV中 |
| 价格 | price | 27 | 不在公域CSV中 |

### 销量

| 特征 | featureEnName | featureId |
|------|-------------|-----------|
| 总销量(SPU) | sales_total3 | 73485 |
| 90天销量 | sales_90d3 | 73484 |
| 1年销量 | sales_363d2 | 73483 |

### 转化/点击/GPM

| 特征 | featureEnName | featureId |
|------|-------------|-----------|
| 近30天GPM | uads_sku_gpm_30d | 75616 |
| 近7天GPM | uads_sku_gpm_7d | 75615 |
| 近3天GPM | uads_sku_gpm_3d | 75614 |
| 近30天CVR | uads_sku_cvr_30d | 75613 |
| 近7天CVR | uads_sku_cvr_7d | 75612 |
| 近3天CVR | uads_sku_cvr_3d | 75611 |
| 近30天CTR | uads_sku_ctr_30d | 75610 |
| 近7天CTR | uads_sku_ctr_7d | 75609 |
| 近3天CTR | uads_sku_ctr_3d | 75608 |

### 评价

| 特征 | featureEnName | featureId |
|------|-------------|-----------|
| 好评率 | good_cmt_rate | 74494 |
| 好评数 | good_cmt_cnt | 74493 |
| 中评数 | mid_cmt_cnt | 74492 |
| 差评数 | bad_cmt_cnt | 74491 |
| 总评价数 | cmt_cnt | 74490 |

### 品牌/店铺

| 特征 | featureEnName | featureId |
|------|-------------|-----------|
| 品牌分层 | brand_level_pub | 75211 |
| 供应商编码 | major_supp_brevity_code3 | 73482 |
| 门店id | store_ids3 | 73486 |

## 查询方式

**使用 `/item` 接口（非 `/sku`）**，SKU ID 放在 `item_id` 字段。

```bash
curl -s -X POST http://content.debugtest.info.jd.local:80/api/datacenter/item \
  -H "Content-Type: application/json" \
  -d '{
    "client_id": "recall-engine-forcontent",
    "pos_id": 1329385,
    "item_id": [100221187943],
    "use_client": true,
    "field_id": [
      {"feature_name": "cid1", "field_id": 20029},
      {"feature_name": "cid2", "field_id": 20030},
      {"feature_name": "cid3", "field_id": 20031}
    ]
  }'
```

## 特征搜索

**查询前必须先搜 CSV，不要凭猜测给 field_id。**

```bash
# 搜索特征中文名（推荐：用特征关键字搜）
grep "一级\|二级\|三级" public_sku_feature_data.csv

# 搜索特征英文名
grep -i "cid1\|cid2\|cid3" public_sku_feature_data.csv
```

**常见搜索映射**：

| 用户说法 | 对应特征 | field_id |
|---------|---------|----------|
| 一级类目 / 一级品类 | cid1 / cid1_name | 20029 / 21332 |
| 二级类目 / 二级品类 | cid2 / cid2_name | 20030 / 21333 |
| 三级类目 / 三级品类 | cid3 / cid3_name | 20031 / 21334 |
| 品牌 | brand | 21（需确认是否在CSV中） |
