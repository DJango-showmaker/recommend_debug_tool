# CommonUADSItemAttrProcessor

## 一句话用途

给已有 `BasicRecallItem` 批量补 UADS / ItemService 属性，把返回字段合并到每个 item 的 `extData`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.TRIGGER` |
| 业务阶段 | 召回后富化 / 属性补齐 |
| 流程位置 | `Recall / Merge 中间结果 -> CommonUADSItemAttrProcessor -> 后续 Merge / Adapter` |
| 典型上游 | 输出 `MaterialItems<brBasicRecallItem>` 的召回或 merge 中间结果 |
| 典型下游 | Merge、Adapter 或继续读取 `extData` 的节点 |
| 作用边界 | 原地补充 item `extData`，不生成 trigger，不新增 recall item |

代码类型来自父类 `TriggerFetchProcessor` 的 `TRIGGER`，但业务上是召回后属性富化。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/CommonUADSItemAttrProcessor.java`
- 父类：`TriggerFetchProcessor`
- Invoker：`CommonUADSItemAttrInvoker`、`CommonUADSItemAttrV2Invoker`
- 配置：`CommonUADSItemAttrConfig`
- 输出类型：`MaterialItems<brBasicRecallItem>`

## 它在整张图里的位置

典型链路：

```text
recall_items -> CommonUADSItemAttrProcessor -> merge / adapter
```

它不消费 trigger，而是消费 `brBasicRecallItem`。

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `MaterialItems`。
- 输出：第 0 个 emit 是原 `MaterialItems`。
- 读 context：不读请求业务字段；数据源来自配置或父类动态数据源。
- 写 context：不写。
- 副作用：原地修改每个 `BasicRecallItem.extData()`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `dataSource` / `dataSourceParamName` | string | 无 | invoker 初始化 | UADS / item service 数据源 |
| `timeout` | int/string | `0` | 等待任务 | 所有并发任务共享总等待时间 |
| `batchSize` | int/string | `-1` | invoker 请求 | 由 invoker 批量请求使用 |
| `uads_item_attr_config.useUADSClient` | boolean | `false` | 分支选择 | true 走 `CommonUADSItemAttrV2Invoker`，false 走老 item service invoker |
| `uads_item_attr_config.contentItemFeature` | object | 无 | 内容属性 | 按 `recallItemId` 请求内容特征 |
| `uads_item_attr_config.skuFeatureList` | list<object> | 无 | SKU 属性 | 按 `subItemId` 请求 SKU 特征 |
| `uads_item_attr_config.authorFeatureList` | object | 无 | 作者属性 | 按 `authorId` 请求作者特征 |

## 真实执行逻辑

1. 父类解析通用配置。
2. 本类解析 `uads_item_attr_config`。
3. 初始化线程池：优先取 Spring bean `itemAttrTaskExecutor`，失败则使用默认静态线程池。
4. `doProcess()` 读取第 0 个输入 `MaterialItems`。
5. 输入为空时记录日志并返回，不 emit。
6. 从每条 doc 中取 `brBasicRecallItem`。
7. 根据 `useUADSClient` 选择新 SDK 或老 item service 分支。
8. 按内容、SKU、作者三类配置分别提交并发任务。
9. 每个任务按 id 聚合 item，请求属性。
10. 返回的属性 map `putAll` 到对应 item 的 `extData`。
11. 等待所有任务完成或超时。
12. emit 原 `MaterialItems`。

## 注意事项 / 已知疑点

- 如果没有配置 `uads_item_attr_config`，`itemAttrConfig` 为空，`doProcess()` 会空指针。
- 输入为空时当前代码返回 0 但不 emit 空 `MaterialItems`。
- 新 SDK 分支的作者属性过滤条件使用 `recallItemId != null`，但实际 idExtractor 读取 `authorId`，这可能放过 `authorId` 为空的 item。
- 所有属性写入 `extData`，同名字段会被后请求结果覆盖。

## 最小可用示例

```json
{
  "id": "uads_item_attr",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.CommonUADSItemAttrProcessor",
  "option": {
    "dataSource": "dataSource/uads[item_attr]",
    "timeout": "40",
    "uads_item_attr_config": {
      "useUADSClient": true,
      "contentItemFeature": {
        "itemType": "VIDEO",
        "levelOneId": 100,
        "featureList": [
          { "levelTwoId": 1, "fieldId": 1001, "featureName": "title" }
        ]
      }
    }
  },
  "depends": [{ "to": "recall_items" }],
  "emits": [{ "to": "recall_items_with_attr" }]
}
```
