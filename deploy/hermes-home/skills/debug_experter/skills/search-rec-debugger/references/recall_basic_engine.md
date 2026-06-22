# recall-basic-engine 代码库参考

## 概览

| 项目 | 值 |
|------|-----|
| 路径 | `../../../recall-basic-engine` |
| 框架 | `com.jd.rec.anyflow` DAG 执行引擎 |
| Processor 数 | 66 个 FlowProcessor 子类 |
| 配置中心 | DUCC (分布式统一配置中心) |

## 架构

```
请求入口 ContentBasicRecallImpl
  → framework() 解析 graphId
    → executeGraphWithId() 加载DAG JSON
      → anyflow引擎按拓扑序执行节点
        → 每个节点 = FlowProcessor 子类
          → parseConfig() 解析 DUCC 配置
          → doProcess() 执行业务逻辑
          → emitOutputData() 传递到下游
      → 收集 resultNodeName 返回
```

## Processor 类型 (ProcessorType)

| 类型 | 数量 | 说明 |
|------|------|------|
| `CONTEXT` | RequestAnalysisProcessor 等 | 解析请求参数，设置 ProcessContext |
| `TRIGGER` | TriggerFetchProcessor 等 | 读取用户行为，产出触发物 |
| `RECALL` | KKVScanProcessor, ES 等 | 根据触发物召回候选 item |
| `MERGE` | BasicRecallCommonPriorityMergeProcessor | 去重+优先级+截断 |
| `ADAPTOR` | RecallResultAdapterProcessor | 转换为输出 DTO |
| `NORMAL` | CommonFilterProcessor 等 | 过滤/条件/重命名 |

## 数据流转

```
ProcessContext → Trigger(MaterialItems<TriggerItem>)
  → Recall(MaterialItems<BasicRecallItem>)
    → Merge(MaterialItems<BasicRecallItem>)
      → Adaptor(List<RecallItem>)
```

## DUCC 配置

### 核心类
- `BizDUCCHolder` - DUCC 客户端
- `BeansHolder` - Spring 持有 BizDUCCHolder 和 DuccListener

### 配置键

| DUCC Key | 用途 |
|----------|------|
| 节点 option 中的 key | 每个节点的配置，DAG JSON 的 option 字段如果是字符串则作为 DUCC key |
| `global_node_close` | Map<vertexName, bool> 动态关闭任意节点 |
| `content_recall_basic_pv_log_switch` | PV 日志开关 |
| `content_recall_basic_pv_log_whitelist` | PV 日志白名单 PIN |

### 节点配置解析流程

1. DAG JSON 的 `option` 字段
2. 如果是 `String` → 当作 DUCC config key → `duccHolder.getConfig(key)` 获取配置 Map
3. 如果是 `Map` → 直接使用
4. `doInitProcessorConfig()` 将 Map 映射到 typed config 对象

## DAG 图结构

```json
{
  "name": "graphId",
  "version": "1.0",
  "processors": [
    {
      "id": "nodeName",
      "opClassName": "com.jd...FlowProcessor",
      "option": "ducc://config/key",
      "depends": [{"to": "upstreamEmitName"}],
      "emits": [{"to": "outputName"}]
    }
  ]
}
```

## 关键文件

| 文件 | 说明 |
|------|------|
| `api/FlowProcessor.java` | 所有节点的抽象基类 |
| `api/GraphInfoController.java` | GET /getGraphInfo 查看图结构 |
| `service/impl/ContentBasicRecallImpl.java` | 请求入口 |
| `operator/utils/BeansHolder.java` | DUCC 持有 |
| `model/ProcessorType.java` | 节点类型枚举 |
| `operator/utils/CommonRecallConfig.java` | JimDB 召回统一配置 |

## DUCC 配置拉取

### 工具

`scripts/ducc_config_loader.py`

```bash
# 拉取 pre 环境全部配置
python ducc_config_loader.py --profile pre

# 按业务域过滤
python ducc_config_loader.py --profile pre --domain video
python ducc_config_loader.py --profile pre --domain mainpage
python ducc_config_loader.py --profile pre --domain live

# 搜索 + 保存
python ducc_config_loader.py --profile pre --search "ICF" -o icf_config.json
python ducc_config_loader.py --profile pre --domain video --search "recall" -o video_recall.json

# 只显示 processor 配置
python ducc_config_loader.py --profile pre --processors
```

### DUCC 环境

| profile | 说明 | 配置项 |
|--------|------|--------|
| `pre` | 预发环境 | 618 |
| `mainpage_prod` | 主页生产 | 321 |
| `video_prod` | 视频生产 | 164 |
| `dianping_prod` | 点评生产 | 166 |
| `float_banner_prod` | 浮窗banner生产 | 80 |
| `live_channel_prod` | 直播频道生产 | 53 |
| `rag_prod` | RAG生产 | 18 |
| `prod` | 全局生产 | ❌ 权限拦截 |

### 业务域（pre 配置内部 key 前缀，用 --domain 过滤）

| domain | pre 中配置项数 |
|--------|-------------|
| video | 94 |
| live | 138 |
| mainpage | 30 |
| rag | 6 |
| float_banner | 2 |
| dianping | 2 |

### DUCC 中间件

- 轻量级远程 KV 配置
- 长轮询 (360s)
- 代码中通过 `BizDUCCHolder.getConfig(key)` 获取
- 节点配置: DAG JSON option 字段 → 如果是 String → 作为 key 查 DUCC
