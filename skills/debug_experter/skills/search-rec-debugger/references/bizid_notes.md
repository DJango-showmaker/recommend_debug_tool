# bizId 映射备注

## 重要说明

**40000000 不是大接口**，源文件 `utils.js` 中的描述有误。

## 正确的 bizId 映射

| bizId | 场景 | 说明 |
|-------|------|------|
| 40000006 | 直播-大接口直播间+sku | **大接口**，BPC=BPC-20230725-0001 |
| 40000001 | 视频-底导 | |
| 40000002 | 大接口-双直播 | |
| 11000000 | 视频-通用沉浸式 | |
| 21000000 | 直播-通用沉浸式 | |
| 10000010 | 视频-沉浸式A版 | **逛频道沉浸式**，BPC=BPC-20230810-0001 |

## 源文件

当前 skill 内优先参考: `./bizid_bpc_mapping.md`

> 原始定义曾来自外部 recommend_debugger 工程，远端部署时不要依赖该绝对路径。

> 注意：不要修改 utils.js 文件，此处的映射是对源文件的补充和修正。

## 接入层 BPC-CCT 配置

接入层通过 `activityId`（BPC）路由到不同的 bizId。详见 [[bpc_cct_config_reference]]

配置文件: `../../../bpc_cct_config`

### 关键关系
- `activityId` (BPC) = 接入层推荐点位 → casLog 的 `activity_id` 字段
- `CCT.bizId` = merger 算法层场景 → algoTraceLog/recallLog 的 `bizId` 参数
- 一个 BPC 可包含多个 CCT，每个 CCT 可将请求路由到不同的 bizId
