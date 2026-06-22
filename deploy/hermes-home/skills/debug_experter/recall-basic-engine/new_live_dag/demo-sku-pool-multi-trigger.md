# demo-sku-pool-multi-trigger 说明

## 1. 当前 demo 图做了什么

- 请求进入后，先通过 `RequestAnalysisProcessor` 解析 `pool_id`
- 用 `UserBehaviorsFetchProcessor` 拉用户点击过的 `sku` 序列
- 以点击 `sku` 作为 trigger，分别走 3 路 `KKVScanProcessor`
- 3 路 key 都按 `sku + pool_id` 拼接
- 最后 merge 输出召回结果

对应图文件：

- `./demo-sku-pool-multi-trigger.json`

## 2. SKU -> SKU trigger key 约定

当前 demo 中 3 路 trigger key 分别写成：

- `sku_2_sku_icf_{brTriggerId}_{pool_id}`
- `sku_2_sku_swing_{brTriggerId}_{pool_id}`
- `sku_2_sku_hot_{brTriggerId}_{pool_id}`

如果线上真实 key 顺序是 `sku + pool`，这个写法是对的。
如果真实线上 key 其实还是你截图那种只带 sku：

- `sku_2_sku_icf_100000018840`

那就把 keyPattern 改回：

- `sku_2_sku_icf_{brTriggerId}`
- `sku_2_sku_swing_{brTriggerId}`
- `sku_2_sku_hot_{brTriggerId}`

是否拼 `pool_id`，取决于算法侧最终落库 key 规范。

## 3. live -> sku meta 多版本 JimDB 说明

你补充的 meta 是典型的 JimDB version key：

```json
{
  "newTargetIndexVersion": "20260406115853",
  "activeTargetIndexVersion": "20260406115853",
  "activeTargetIndexVersionHistory": "20260403121838,20260402125600,20260401131421",
  "20260406115853": "LIVE_SKU_REAL_INVERTED_VERSION_DETAIL_20260406115853"
}
```

这类数据建议按两步解析：

1. 先读 versionInfoKey，取 `activeTargetIndexVersion`
2. 再用该 version 取 detail key

按你给的例子：

1. `activeTargetIndexVersion = 20260406115853`
2. detail key = `LIVE_SKU_REAL_INVERTED_VERSION_DETAIL_20260406115853`

然后再从 detail 配置里拿真正的 `targetIndexName`。

最终业务 key 推荐按下面方式构造：

```text
finalJimKey = {resolvedPrefix}_{liveId}
```

例如：

```text
resolvedPrefix = live_sku_real_inverted_20260406115853
liveId = 10146510308821
finalJimKey = live_sku_real_inverted_20260406115853_10146510308821
```

## 4. 在这个仓库里的落法建议

当前分支已经原生支持 JimDB 多版本读取能力。

关键实现入口：

- `DefaultJimDBRecallProcessor`
- `versionInfoKey`
- 内置占位符 key 是 `__version_target_index_name__`

读取逻辑已经在引擎里打通：

1. 节点配置 `versionInfoKey`
2. 在线读侧自动读取 `activeTargetIndexVersion`
3. 再根据 `<version> -> detailKey` 读取 detail
4. 读取 `targetIndexName`
5. 把结果注入占位符 key `__version_target_index_name__`
6. 最终正常参与 `keyPattern` 替换

所以 `live -> sku meta` 不需要额外扩一个 version-resolve processor，直接在 KV/KKV/属性扩展节点上配置即可。

适合承接 `live -> sku meta` 的算子仍然是：

- `ContentExpandAttrRecallProcessor`

链路可以理解成：

```mermaid
flowchart LR
    A["live recall result"] --> B["ContentExpandAttrRecallProcessor"]
    B --> C["live -> sku meta expand"]
```

## 5. demo 阶段推荐配置

如果要按当前分支的正式能力来写，建议直接配成 version JimDB：

```json
{
  "id": "live_sku_meta_expand",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.ContentExpandAttrRecallProcessor",
  "option": {
    "dataSource": "dataSource/jimDb[24683]",
    "versionInfoKey": "LIVE_SKU_REAL_INVERTED_VERSION_INFO",
    "keyPattern": "{__version_target_index_name__}_{contentId}",
    "valuePattern": "brItemId:brAuthorId,brSkuType;",
    "type": "2",
    "timeout": "50",
    "matchName": "live_sku_meta_expand",
    "triggerCountPerKey": "100",
    "needDupExtData": true
  }
}
```

这里的 `contentId` 是否要改成 `liveId`，取决于你们这条 live 结果在引擎里的主键字段命名。

如果 version 元数据和业务数据不在同一个 JimDB 集群，还可以补：

```json
{
  "versionInfoDataSource": "dataSource/jimDb[24683]",
  "versionInfoCacheSeconds": 60
}
```

其中：

- `versionInfoDataSource` 可单独指定元数据集群
- `versionInfoCacheSeconds` 默认就是 60 秒

## 6. 后续如果要做成正式版

正式版直接依赖当前分支能力即可，关键点只有两个：

1. 必须配置 `versionInfoKey`
2. `keyPattern` 里必须使用 `{__version_target_index_name__}`

这样线上切版本时就不需要改 DAG 文件。
