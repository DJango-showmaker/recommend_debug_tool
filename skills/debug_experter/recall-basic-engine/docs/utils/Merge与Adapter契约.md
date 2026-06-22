# Merge 与 Adapter 契约

这份文档专门讲两件事：

- `BasicRecallCommonPriorityMergeProcessor` 到底给下游准备了什么
- `RecallResultAdapterProcessor` 到底依赖上游准备好什么

如果这层契约没看明白，很容易出现：

- Merge 看起来配对了，但输出缺字段
- Adapter 配了 `needTriggerInfo` / `needNameList`，结果却没东西

## 1. Merge 输入和输出都是什么

`BasicRecallCommonPriorityMergeProcessor` 的输入是多路 `MaterialItems`。  
每个 `MaterialItems` 里包的是 `SimpleDoc`，真正业务对象是其中的 `BasicRecallItem`。

它的输出还是 `MaterialItems`，只是内容已经被：

- 合并
- 去重
- 截断

## 2. Merge 依赖哪些字段

对当前这条链路来说，Merge 最依赖的是上游 recall 节点已经给每条 item 填好：

- `matchName`
- `matchPriority`
- `jimKey`
- `recallItemKey`

其中：

- `matchPriority` 决定分组
- `recallItemKey` 决定去重
- `jimKey` 会被用来补 `keyList`

## 3. Merge 真正会给下游补什么

### `needMatchNameList`

开启后，Merge 会把每条 item 自己的 `matchName` 填进 `matchNameList`。  
如果后面发生跨路去重，还会把被合并掉那条路的 `matchName` 也追加进去。

### `needKeyList`

开启后，Merge 会把每条 item 的 `jimKey` 填进 `keyList`。  
如果后面发生跨路去重，也会把被合并掉那条的 `jimKey` 追加进去。

## 4. Adapter 哪些功能依赖 Merge 先做准备

### `needNameList`

`RecallResultAdapterProcessor` 会尝试输出 `matchNameList`，但它自己不会生成这份列表。  
这份数据要么来自：

- Merge 开启 `needMatchNameList`
- 要么处于 trace debug 模式

### `needKeyList`

同理，Adapter 也不会自己生成 `keyList`。  
它依赖 Merge 开启 `needKeyList`，或者处于 trace debug。

### `needTriggerInfo`

这个开关的名字很容易让人误会。  
当前实现里，它不是去读 `triggerItem.triggerKey()`，而是：

- 如果 `keyList` 不为空
- 取 `keyList[0]`
- 输出到 `extInfo.triggerKey`

所以它真正依赖的是 **Merge 先把 `keyList` 准备好**。

### `needSearchInfo`

这个开关才更接近“把 recall / trigger 搜索信息原样带出来”：

- `recallJimKey`
- `triggerId`
- `triggerType`
- `triggerScore`
- `triggerJimKey`
- `valueScore`

这部分主要依赖 recall item 本身仍然保留了 `triggerItem`。

## 5. 一个最常见的误会

### 误会版本

> “我在 Adapter 上开了 `needTriggerInfo=true`，为什么没有 trigger 信息？”

### 当前实现下的真实解释

因为这个开关拿的不是 `triggerItem`，而是 `keyList` 的第一个元素。  
如果上游 Merge 没准备 `keyList`，这里就不会有值。

## 6. Merge 的两个顺序维度

### `matchPriority`

Merge 会先按 `matchPriority` 分组。

### `depends` 顺序

同优先级组内，输入顺序会影响：

- `index`
- `snake`

这两个模式下的结果顺序和去重“谁先保留”，都和上游依赖顺序相关。

## 7. 当前实现里最值得显眼记住的事实

- Merge 先看 `matchPriority`，不是只看 `depends`
- 但同优先级组里，`depends` 顺序依然很重要
- Adapter 的 `needNameList` / `needKeyList` / `needTriggerInfo` 都不是完全独立的开关
- `needTriggerInfo` 当前更接近“把第一条 keyList 写出来”，不等于“输出真实 trigger 详情”

## 8. 推荐排查顺序

当输出字段不对时，建议按下面顺序查：

1. 上游 recall item 有没有 `matchName`、`matchPriority`、`jimKey`
2. Merge 有没有开 `needMatchNameList` / `needKeyList`
3. Merge 前后有没有被跨路去重
4. Adapter 开的是 `needTriggerInfo` 还是 `needSearchInfo`
5. 请求里有没有 `recallCount` 把结果提前截断
