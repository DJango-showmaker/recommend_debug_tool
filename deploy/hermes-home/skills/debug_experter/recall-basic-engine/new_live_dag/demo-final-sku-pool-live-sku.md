# demo-final-sku-pool-live-sku 说明

## 1. 目标链路

这个图现在改成 3 端 i2i：

- `userId -> sku_list`
- `sku_list -> sku_list`
- `sku + pool_id -> live_ids`

最终返回的是直播间 `live_id`，不再是先召回 live 再走 `ContentExpandAttrRecallProcessor` 扩属性。

对应图文件：

- `./demo-final-sku-pool-live-sku.json`

## 2. 当前 DAG 节点语义

1. `requestProcessor`
   解析请求，并把 `pool_id` 放进 `process_ctx`
2. `user_sku_sequence_trigger`
   从用户特征里拿 `sku` 序列，作为第一跳 trigger
3. `sku_to_sku_i2i_recall`
   用第一跳 `sku` 去查第二跳 `sku`
4. `sku_to_live_recall`
   用第二跳 `sku + pool_id` 去查直播间 `live_ids`
5. `merge + adaptor`
   合并后输出最终直播间结果

## 3. 为什么这里不能用 ContentExpandAttrRecallProcessor

`ContentExpandAttrRecallProcessor` 的语义是：

- 输入是已召回的内容 item
- 再按内容主键做属性扩展

它更适合：

- `liveId -> skuMeta`
- `contentId -> attr`

但你现在要的是第二跳召回：

- 输入是 `sku`
- 输出还是一批新召回的 `live_id`

这本质上仍然是 KKV recall，不是 attr expand，所以这里应该继续用 `KKVScanProcessor`。

## 4. 第二跳 live KKV 的配置方式

第二跳节点核心配置如下：

```json
{
  "id": "sku_to_live_recall",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.KKVScanProcessor",
  "option": {
    "dataSource": "dataSource/jimDb[24683]",
    "versionInfoKey": "LIVE_SKU_REAL_INVERTED_VERSION_INFO",
    "keyPattern": "{__version_target_index_name__}_{brTriggerId}_{pool_id}",
    "valuePattern": "brItemId:brValueScore;"
  }
}
```

这里的含义是：

- `brTriggerId` 来自上一跳 `sku_to_sku_i2i_recall` 的召回结果 `brItemId`
- `pool_id` 来自请求上下文
- `{__version_target_index_name__}` 由引擎根据 `versionInfoKey` 自动解析

所以第二跳最终 key 会变成：

```text
{resolved_prefix}_{sku}_{pool_id}
```

例如：

```text
live_sku_real_inverted_20260406115853_100000018840_1
```

## 5. JimDB 多版本读取

当前分支已经支持在 `KKVScanProcessor` 上直接配置多版本 JimDB：

- `versionInfoKey`
- `versionInfoDataSource`
- `versionInfoCacheSeconds`
- `{__version_target_index_name__}`

读取逻辑是：

1. 读取 `versionInfoKey`
2. 取 `activeTargetIndexVersion`
3. 再拿 `<version> -> detailKey`
4. 从 detail 里取 `targetIndexName`
5. 注入到 `{__version_target_index_name__}`

所以这里不需要单独扩一个版本解析 processor，也不需要 `ContentExpandAttrRecallProcessor`。

## 6. 需要你确认的唯一一件事

当前 demo 默认假设第二跳 live KKV 的真实 key 规范是：

```text
{resolved_prefix}_{sku}_{pool_id}
```

如果线上真实 key 不是这个格式，而是：

- 只带 `sku`
- 或者 `pool_id` 在前
- 或者中间还有业务分隔段

那只需要改 `keyPattern`，不用改 DAG 结构。
