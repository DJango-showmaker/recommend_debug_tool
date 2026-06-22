# MultiSourceItemAttrProcessor

## 一句话用途

在 `CommonUADSItemAttrProcessor` 基础上支持多来源属性补齐：可从 UADS 或 JimDB 给已有 item 补 `extData`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | 召回后富化 / 属性补齐 |
| 流程位置 | `Recall / Merge 中间结果 -> MultiSourceItemAttrProcessor -> 后续 Merge / Adapter` |
| 典型上游 | 输出 `MaterialItems<brBasicRecallItem>` 的召回或 merge 中间结果 |
| 典型下游 | Merge、Adapter 或继续读取 `extData` 的节点 |
| 作用边界 | 原地补充 item `extData`，不生成 trigger，不新增 recall item |

代码类型继承自 `TriggerFetchProcessor`，但业务上是 item 属性富化。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/MultiSourceItemAttrProcessor.java`
- 父类：`CommonUADSItemAttrProcessor`
- Invoker：`CommonUADSItemAttrV2Invoker`、`CommonJimDBItemAttrInvoker`
- 配置：`MultiSourceItemAttrConfig`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 它在整张图里的位置

典型链路：

```text
recall_items -> MultiSourceItemAttrProcessor -> merge / adapter
```

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `MaterialItems`。
- 输出：第 0 个 emit 是原 `MaterialItems`。
- 读 context：JimDB source 中 key pattern 可能通过公共请求上下文替换。
- 写 context：不写。
- 副作用：原地修改 `BasicRecallItem.extData()`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | UADS 或 JimDB 数据源 |
| `timeout` | int/string | `0` | 等待任务 | 并发任务总等待时间 |
| `multi_source_item_attr_config.itemAttrSourceType` | enum | 无 | 分支选择 | `UADS` 或 `JIMDB` |
| `multi_source_item_attr_config.contentItemFeature` | object | 无 | 内容属性 | 按 `recallItemId` 补属性 |
| `multi_source_item_attr_config.skuFeatureList` | list<object> | 无 | SKU 属性 | 按 `subItemId` 补属性 |
| `multi_source_item_attr_config.authorFeatureList` | object | 无 | 作者属性 | 按 `authorId` 配置意图补属性 |
| `multi_source_item_attr_config.jimDBSourceConfig` | object | 无 | JimDB 分支 | JimDB key/value pattern、shard 等 |

`multi_source_item_attr_config` 继承 `CommonUADSItemAttrConfig`，因此 featureList 配置结构与 `CommonUADSItemAttrProcessor` 基本一致。

## 真实执行逻辑

1. 父类先解析 `uads_item_attr_config` 和通用配置。
2. 本类解析 `multi_source_item_attr_config`。
3. 将 `multiSourceItemAttrConfig` 同时写入 recallConfig，并调用 `setItemAttrConfig()` 复用父类能力。
4. `doProcess()` 读取第 0 个输入 `MaterialItems`。
5. 输入为空时返回，不 emit。
6. `itemAttrSourceType=UADS` 时，调用父类新 SDK UADS 分支。
7. `itemAttrSourceType=JIMDB` 时，使用 `CommonJimDBItemAttrInvoker`。
8. 结果属性写入每个 item 的 `extData`。
9. emit 原 `MaterialItems`。

## JimDB 分支配置

`jimDBSourceConfig` 当前字段：

| 字段 | 作用 |
| --- | --- |
| `jimKeyPattern` | 生成 JimDB key |
| `keyPatternParamName` | 设计上支持动态 key pattern，具体消费在 invoker 中确认 |
| `jimValuePattern` | 解析 JimDB value |
| `valuePatternParamName` | 设计上支持动态 value pattern，具体消费在 invoker 中确认 |
| `shardNum` | JimDB shard 配置 |

## 注意事项 / 已知疑点

- 如果没有配置 `multi_source_item_attr_config`，`multiSourceItemAttrConfig` 为空，`doProcess()` 会空指针。
- JimDB 分支作者属性过滤条件使用 `recallItemId != null`，但 idExtractor 读取 `authorId`，和父类 UADS 分支有类似风险。
- 不支持除 `UADS` / `JIMDB` 之外的来源，其他值会抛运行时异常。

## 最小可用示例

```json
{
  "id": "multi_source_item_attr",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.MultiSourceItemAttrProcessor",
  "option": {
    "dataSource": "dataSource/jimDb[item_attr]",
    "timeout": "40",
    "multi_source_item_attr_config": {
      "itemAttrSourceType": "JIMDB",
      "jimDBSourceConfig": {
        "jimKeyPattern": "item_attr_%s",
        "jimValuePattern": "title|imgUrl,"
      },
      "contentItemFeature": {
        "itemType": "VIDEO",
        "featureList": [
          { "featureName": "title" },
          { "featureName": "imgUrl" }
        ]
      }
    }
  },
  "depends": [{ "to": "recall_items" }],
  "emits": [{ "to": "recall_items_with_multi_attr" }]
}
```
