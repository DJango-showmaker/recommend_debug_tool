# MainPageLiveSkuFilterProcessor

## 一句话用途

根据一组无效 item key 过滤已有的直播 SKU 召回结果，输出过滤后的 `MaterialItems<brBasicRecallItem>`。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 召回后过滤 / 结构转换 |
| 流程位置 | `Recall -> MainPageLiveSkuFilterProcessor -> Merge / Adapter` |
| 典型上游 | 一路 `MaterialItems<brBasicRecallItem>` 和一路无效 key `Set` |
| 典型下游 | `BasicRecallCommonPriorityMergeProcessor`、`RecallResultAdapterProcessor` |
| 作用边界 | 只过滤已有 item，不生成新 item，不写 `ProcessContext` |

代码类型返回 `CONTEXT`，但业务行为不是上下文准备，而是召回后 item 过滤。

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/MainPageLiveSkuFilterProcessor.java`
- 父类：`FlowProcessor`
- 输入/输出：`MaterialItems<brBasicRecallItem>`

## 它在整张图里的位置

典型链路：

```text
recall_items + invalid_key_set -> MainPageLiveSkuFilterProcessor -> filtered_items
```

## 输入 / 输出 / context

- `dataSetUp()` 声明 named dependency 0 为 `MaterialItems`，named dependency 1 为 `Set`。
- `doProcess()` 实际读取 anonymous input 0 和 1。
- 输出：named emit 0 声明为 `MaterialItems`，实际 emit 下标 0。
- 读 context：不读。
- 写 context：不写。

## 当前真正生效的 option 字段

当前实现没有读取业务 option。`config()` 只是透传原始 option。

可以写：

```json
"option": {}
```

## 真实执行逻辑

1. `dataSetUp()` 声明两个输入和一个输出。
2. `doProcess()` 读取 `MaterialItems` 和无效 key `Set`。
3. 输入 items 为空时原样返回。
4. 无效 key 集合为空时原样返回。
5. 把无效 key 全部转成 string。
6. 遍历每个 `SimpleDoc` 中的 `brBasicRecallItem`。
7. 如果 `BasicRecallItem.recallItemKey()` 命中无效 key，则过滤掉。
8. 输出新的 `MaterialItems`。

## 注意事项 / 已知疑点

- `dataSetUp()` 使用 named dependency，但 `doProcess()` 使用 `getAnonymousInput()`，图配置方式必须实测；这很可能是当前实现的接图风险点。
- `emitOutputData()` 传入的 count 使用原始 `items.getOutputCount()`，不是过滤后的 `newItems.getOutputCount()`。
- 如果输入 `items` 为 null，`doProcess()` 末尾访问 `items.getOutputCount()` 可能触发异常。
- 当前实现假设每条 `SimpleDoc` 都有 `brBasicRecallItem`，缺失时会在取 `recallItemKey()` 时异常。

## 最小可用示例

由于当前代码声明和读取方式不一致，下面示例只表达业务意图，实际接图需要按运行时图引擎行为确认 named / anonymous 输入：

```json
{
  "id": "main_page_live_sku_filter",
  "opClassName": "com.jd.gie.content.recall.basic.operator.processor.MainPageLiveSkuFilterProcessor",
  "option": {},
  "depends": [
    { "to": "live_recall_items" },
    { "to": "invalid_live_item_keys" }
  ],
  "emits": [{ "to": "filtered_live_recall_items" }]
}
```
