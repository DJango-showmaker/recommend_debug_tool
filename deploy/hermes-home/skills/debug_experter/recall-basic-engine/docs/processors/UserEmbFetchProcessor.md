# UserEmbFetchProcessor

## 一句话用途

先从 JimDB 查当前环境对应的模型名，再调用模型预测 JSF 服务获取用户 embedding，并写入 `ProcessContext["user_embedding"]`，供向量召回节点使用。

## 类型 / 阶段 / 流程位置

| 维度 | 结论 |
| --- | --- |
| 代码类型 | `ProcessorType.CONTEXT` |
| 业务阶段 | 过滤数据 / 上下文准备 / 向量准备 |
| 流程位置 | `process_ctx -> UserEmbFetchProcessor -> EmbRecallProcessor` |
| 典型上游 | `RequestAnalysisProcessor` |
| 典型下游 | `Ha3EmbRecallProcessor`、`VearchEmbRecallProcessor`、`TianjiEmbRecallProcessor` |
| 作用边界 | 写用户向量到 `ProcessContext`，不生成 trigger 或 recall item |

## 代码定位

- Processor：`src/main/java/com/jd/gie/content/recall/basic/operator/processor/UserEmbFetchProcessor.java`
- 父类：`FlowProcessor`
- 输出类型：`ProcessContext`
- 写入字段：`user_embedding`

## 输入 / 输出 / context

- 输入：第 0 个匿名依赖是 `ProcessContext`。
- 输出：第 0 个 emit 是同一个 `ProcessContext`。
- 读 context/request：`pin`、`requestId`。
- 写 context：`contextData["user_embedding"] -> List<Float>`。

预测失败、配置缺失、pin 缺失或返回为空时，仍会 emit 原 `ProcessContext`。

## 当前真正生效的 option 字段

| 字段 | 类型 | 默认值 | 生效阶段 | 影响 |
| --- | --- | --- | --- | --- |
| `modelKey` | string | 无 | 模型名查找 | 和 `deploymentEnv` 拼成 JimDB key |
| `deploymentEnv` | string | `prod` | 模型名查找 | 拼接模型 lookup key |
| `modelNameDataSource` | string | 无 | JimDB 读取 | 查模型名的数据源 |
| `jsfDataSource` | string | 无 | JSF 调用 | 模型预测服务数据源 |
| `embeddingDim` | int/string | `128` | 返回校验 | 校验返回向量长度是否是维度整数倍 |

## 真实执行逻辑

1. 读取第 0 个 `ProcessContext`。
2. 校验 `modelKey`、`modelNameDataSource`、`jsfDataSource`。
3. 从 request 或 context 取 `pin`，为空则直接返回。
4. 拼模型名 key：`modelKey + "_" + deploymentEnv`。
5. 从 `modelNameDataSource` 对应的 JimDB 读取真实 `modelName`。
6. 从 `jsfDataSource` 构造模型预测 `Proxy`。
7. 组装 `FeatureServiceRequest`：
   - common 特征：week、month、day、hour、minute、pit_index、page_id、`user_log_acct`。
   - item 特征：`cmt_id = 0`。
   - identity：小写 pin 和一个 0 item。
   - header：modelName、requestId。
8. 调用 `proxy.Proxy(request)`，并设置 protobuf RPC attachment。
9. 只接受 `ErrorCode.OK` 或 `ERROR_PARTIAL_FAILED`。
10. 从第 0 个 output tensor 读取 float 列表。
11. 如果向量长度不是 `embeddingDim` 的整数倍，记录错误但仍写入。
12. 写入 `contextData["user_embedding"]`。
13. emit `ProcessContext`。

## 注意事项

- 本节点写入的固定 key 是 `user_embedding`；向量召回节点的 `queryVecParamName` 需要配到这个 key 或后续转换后的 key。
- `embeddingDim` 只做校验，不会截断或修正向量。
- 请求特征目前是固定模板，不从 option 扩展。
- 失败路径都会吞掉异常并继续输出 context，因此下游要能处理向量缺失。
