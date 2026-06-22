# JimDB Live SKU 协同开发交接

## 目标

为 `live_sku` 这条链路补齐一套独立的 JimDB 方案，覆盖三个项目：

- `cke-commen-trank`
- `content-rec-huginn`
- `recall-basic-engine`

要求：

- 尽量不侵入现有 ES 实时消费链路
- JimDB 实时消费独立实现
- 读写协议统一
- 支持版本切换和回滚

## 已确认的协议

JimDB 版本协议采用两层元数据结构。

### 1. version info key

示例：

```text
LIVE_SKU_REAL_INVERTED_VERSION_INFO
```

类型：

- `hash`

字段约定：

- `newTargetIndexVersion`
- `activeTargetIndexVersion`
- `activeTargetIndexVersionHistory`
- `<version> -> <detailKey>`

说明：

- `newTargetIndexVersion`
  - 离线全量写入端设置
  - 表示新版本已经准备好，实时端应该开始追平
- `activeTargetIndexVersion`
  - 实时消费端设置
  - 表示当前在线读侧应该读取的生效版本
- `activeTargetIndexVersionHistory`
  - 实时消费端维护
  - 最多保留最近 30 个历史 active 版本
  - 最近的放最前面
- `<version> -> <detailKey>`
  - 版本到 detail key 的映射

示例：

```json
{
  "newTargetIndexVersion": "20260318160000",
  "activeTargetIndexVersion": "20260317153000",
  "activeTargetIndexVersionHistory": "20260317153000,20260316153000",
  "20260318160000": "LIVE_SKU_REAL_INVERTED_VERSION_DETAIL_20260318160000",
  "20260317153000": "LIVE_SKU_REAL_INVERTED_VERSION_DETAIL_20260317153000"
}
```

### 2. version detail key

示例：

```text
LIVE_SKU_REAL_INVERTED_VERSION_DETAIL_20260318160000
```

类型：

- `string(json)`

关键字段：

- `targetIndexName`
- `version`
- `group`
- `token`
- `topic`
- `target_realtime_stamp`

说明：

- `targetIndexName`
  - 统一协议主字段
  - 在 JimDB 场景下表示业务 key prefix

示例：

```json
{
  "targetIndexName": "live_sku_real_inverted_20260318160000",
  "version": "20260318160000",
  "group": "liveSkuUpdateGroup2",
  "token": "token-xxx",
  "topic": "live_sku_rt_topic",
  "target_realtime_stamp": "1773763199"
}
```

## 三端职责划分

### 1. 离线全量写入端

项目：

- `cke-commen-trank`

配置文件：

- [/Users/lvshaohai.1/workspace/cke-commen-trank/src/main/resources/conf/data_sync/live_sku_inverted_idx_sync_jimdb.json](/Users/lvshaohai.1/workspace/cke-commen-trank/src/main/resources/conf/data_sync/live_sku_inverted_idx_sync_jimdb.json)

职责：

- 生成新版本号
- 写全量 JimDB 主数据
- 选择可用消费组
- 必要时 reset MQ offset
- 写 version detail
- 更新 version info 中的 `<version> -> <detailKey>`
- 最后更新 `newTargetIndexVersion`

注意：

- 离线端不能覆盖 `activeTargetIndexVersion`
- 离线端不能覆盖 `activeTargetIndexVersionHistory`

### 2. 实时消费写入端

项目：

- `content-rec-huginn`

目标：

- 独立实现 JimDB 实时消费链路
- 不改现有 ES 通用实时消费主链路，或尽量少改

职责：

- 读取 `LIVE_SKU_REAL_INVERTED_VERSION_INFO`
- 识别 `newTargetIndexVersion`
- 根据 detail 中的 `group/topic/token/target_realtime_stamp` 启动 batch 追平
- 追平后切换 `activeTargetIndexVersion`
- 维护 `activeTargetIndexVersionHistory`，最多 30 个
- 持续 realtime 消费写入 JimDB 业务数据

### 3. 在线读取端

项目：

- `recall-basic-engine`

职责：

- KV/KKV 在线读取时，按版本协议找到当前有效业务 key prefix
- 优先读取 `activeTargetIndexVersion`
- 再读 detail，取 `targetIndexName`
- 最终拼接业务 key 进行读取

## 当前确认的关键判断

### 1. 不能让在线侧直接跟 `newTargetIndexVersion` 绑定

原因：

- `newTargetIndexVersion` 表示新版本已建立，实时端应开始追平
- 不是“在线立即切读新版本”
- 如果在线直接切过去，可能会读到尚未追平增量的不完整数据

结论：

- 在线读侧应基于 `activeTargetIndexVersion`

### 2. `activeTargetIndexVersionHistory` 需要最多保留 30 个

约定：

- 只保留曾经真正 active 过的版本
- 最近的放最前面
- 去重
- 最多 30 个

### 3. JimDB 实时消费要独立实现

结论：

- 不建议把 JimDB 强行塞进现有 ES 通用链路
- 不建议让 `JimDBStoreService` 继承 `ESStoreService`
- 应该做独立的 Job 和独立的 StoreService

## 当前对 `content-rec-huginn` 的设计结论

参考类：

- [/Users/lvshaohai.1/workspace/content-rec-huginn/content-rec-huginn-infra-impl/src/main/java/com/jd/content/distribute/content/rec/huginn/infra/jobs/service/impl/ESStoreService.java](/Users/lvshaohai.1/workspace/content-rec-huginn/content-rec-huginn-infra-impl/src/main/java/com/jd/content/distribute/content/rec/huginn/infra/jobs/service/impl/ESStoreService.java)
- [/Users/lvshaohai.1/workspace/content-rec-huginn/content-rec-huginn-infra-impl/src/main/java/com/jd/content/distribute/content/rec/huginn/infra/jobs/service/StoreService.java](/Users/lvshaohai.1/workspace/content-rec-huginn/content-rec-huginn-infra-impl/src/main/java/com/jd/content/distribute/content/rec/huginn/infra/jobs/service/StoreService.java)

设计原则：

- `JimDBStoreService` 仅负责存储适配
- 版本切换逻辑不放入 `JimDBStoreService`
- MQ 消费调度、batch/realtime 切换、active/history 维护放在独立 Job 中

### 建议的 `JimDBStoreService` 职责

接口形态继续与 `ESStoreService` 一致：

```java
public class JimDBStoreService implements StoreService {
  @Override
  public void store(Object obj) {
  }

  @Override
  public Object read(Object param) {
    return null;
  }

  @Override
  public Object switchIndex(Object param) {
    return null;
  }

  @Override
  public Object searchItemInfo(Object param) {
    return null;
  }
}
```

但语义按 JimDB 定义：

- `store(Object obj)`
  - 写入或删除 JimDB 业务 key
- `read(Object param)`
  - 按完整 key 读 value
- `switchIndex(Object param)`
  - JimDB 不承载 ES alias 语义
  - 可返回 `null` 或显式不支持
- `searchItemInfo(Object param)`
  - 供排查使用，按 key 查当前存储值

建议新增参数类，例如：

- `JimDBStoreParam`

建议字段：

- `clusterBeanName`
- `targetPrefix`
- `primaryKey`
- `value`
- `delete`
- `expireDays`
- `keyDelimiter`

最终业务写入形态：

```text
{targetPrefix}_{primaryKey} -> value
```

示例：

```text
live_sku_real_inverted_20260318160000_12345 -> liveId1:score1,authorId1;liveId2:score2,authorId2;
```

## MQ 数据格式约定

用户已确认：

- MQ 消息格式为 `json`
- 字段与离线全量配置保持一致

对应配置文件：

- [/Users/lvshaohai.1/workspace/cke-commen-trank/src/main/resources/conf/data_sync/live_sku_inverted_idx_sync_jimdb.json](/Users/lvshaohai.1/workspace/cke-commen-trank/src/main/resources/conf/data_sync/live_sku_inverted_idx_sync_jimdb.json)

当前理解：

- 主键字段：`main_id`
- value 字段：由配置中的业务聚合字段决定，例如 `agg_index_value`
- 在线实时写入时，value 结构与离线全量保持一致

## 待读取端格式

目标 value 示例：

```text
liveId1:score1,authorId1;liveId2:score2,authorId2;
```

说明：

- `;` 为元素分隔符
- `,` 为元素属性分隔符
- `:` 用于拆 `liveId` 与 `score`

对应解析后的语义：

```text
[
  { liveId: liveId1, score: score1, authorId: authorId1 },
  { liveId: liveId2, score: score2, authorId: authorId2 }
]
```

## 下一步待实现事项

### A. `content-rec-huginn`

1. 设计并实现独立的 `JimDBStoreService`
2. 设计并实现独立的 `LiveSkuJimDBUpdateJob`
3. 独立维护：
  - `activeTargetIndexVersion`
  - `activeTargetIndexVersionHistory`
4. 确保不侵入现有 ES 主链路

### B. `recall-basic-engine`

1. 为 KV/KKV 增加基于 version info/detail 的版本读取能力
2. 优先读取 `activeTargetIndexVersion`
3. 为最终 `targetIndexName` 增加本地缓存，避免每次两次 JimDB 请求

### C. `cke-commen-trank`

1. 确认写 version info 时保留 active 相关字段
2. 避免把 `activeTargetIndexVersion` 和 `activeTargetIndexVersionHistory` 当成版本映射处理

## 关键风险点

1. 在线读侧如果直接跟 `newTargetIndexVersion` 走，会提前切流量
2. 实时端如果切 active 后不维护 history，会丢失快速回滚能力
3. 回滚 `activeTargetIndexVersion` 时，需要确保对应 detail key 和业务数据仍存在
4. 如果旧版本实时消费停得太早，回滚后可能数据不再新鲜

## 建议的继续开发顺序

1. 先在 `content-rec-huginn` 把独立的 JimDB 实时消费链路设计完整
2. 再在 `recall-basic-engine` 接入 `activeTargetIndexVersion` 读协议
3. 最后回看 `cke-commen-trank`，确认离线写协议不会覆盖 active 字段

## 当前最后一个明确需求

用户要求：

- 参考 `public class ESStoreService implements StoreService`
- 重新设计一个独立的 `JimDBStoreService`
- 不要把 JimDB 和 ES 强耦合
- 不要大改现有代码
- 尽量让 JimDB 实时消费独立出来实现
