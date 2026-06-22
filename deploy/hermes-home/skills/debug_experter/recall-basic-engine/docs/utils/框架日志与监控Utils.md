# 框架日志与监控 Utils

## 一句话用途

解释所有 processor 通过 `FlowProcessor` 共同使用的日志、trace、PV log、业务计数和监控工具。

## 覆盖类

- `LogUtil`
- `TraceUtils`
- `RequestUtils`
- `RecallMonitorUtils`
- `MonitorUtils`
- `PVLogInfoUtils`
- `BizCounterLogUtils`

## FlowProcessor 中的调用位置

`FlowProcessor.process()` 会统一完成：

1. `preExecute()` 解析配置。
2. 根据请求中的 `debug` / `isDebug` 设置 `TraceUtils.putTraceDebug()`。
3. 判断节点开关和请求级超时。
4. 包裹 `doProcess()`，失败或超时时 emit 空值。
5. `emitOutputData()` 上报 outputCount、写 PV log、写业务计数 log。
6. `afterExecute()` 清理 trace debug、nodeId、MDC。

因此这些 utils 不是某个 processor 的私有行为，而是几乎所有节点的共同运行环境。

## LogUtil

`LogUtil.info/warn/error/debug()` 会自动在日志前加：

```text
nodeId graphId requestId
```

同时会调用 `TraceUtils.traceLogConvert()`。如果当前是 trace debug，请求日志也会进入当前节点的 `TraceData`。

`LogUtil.isDebugEnabled()` 等方法当前返回的是 `TraceUtils.isTraceDebug()`，不是底层 logger 的开关。

## TraceUtils

trace debug 开关保存在 `ContextUtils`：

```text
_internal_is_debug
```

`FlowProcessor.preExecute()` 读取请求中的 `debug` / `isDebug`，值为字符串 `"true"` 时开启。

每个节点会创建一个 `TraceData`，key 是：

```text
nodeId + "_trace"
```

`TraceUtils.addTraceLog()` 只有在 trace debug 开启时才写入；普通日志不会自动生成完整 trace。

## RequestUtils

`getProcessContextValue(processContext, key)` 有两种读取方式：

| key 形态 | 行为 |
| --- | --- |
| `a` | 直接调用 `ProcessContextUtil.getValueFromProcessContext(processContext, "a")` |
| `a.b` | 先取 `a`，要求它是 Map，再取其中的 `b` |

只支持一层点号拆分；`a.b.c` 不会递归到第三层。

`getContextData()` 直接读 `processContext.contextData[key].value`，常被模板或特殊 invoker 用来取上下文副作用。

请求级超时判断使用：

- `contextData[REQUEST_START_TIME]`
- `contextData[REQUEST_TIMEOUT]`

`isRequestTimeout()` 判断为：

```text
当前时间 - requestStartTime > requestTimeout * 1.1
```

`setRequestContext()` / `getRequestContext()` 把当前 `ProcessContext` 放到 `ContextUtils`，供 invoker 中没有显式入参的位置读取。

## RecallMonitorUtils 与 MonitorUtils

`RecallMonitorUtils.getEnvUmpKey(key)` 会加环境前缀：

- 优先读 `ContextUtils.get("ENV")`
- 取不到时用 `BeansHolder.getEnvHolder().isPre()` 判断 `pre` / `prod`

常见 processor 级 key：

- `processor.doProcess`
- `processor.auto.abort`
- `processor.process.timeout`

`MonitorUtils` 主要在 invoker 和少数 processor 中上报：

- cache hit ratio：`reportCacheHit(total, miss, size)`
- JimDB response count：`reportJimResponseCount()`
- 通用 count：`reportCommonCountMonitor()`

这些 count 都通过 `watcher.closeWithElapsedTime(count, TimeUnit.MILLISECONDS)` 上报，是“借用耗时字段表达数值”的监控口径。

## PVLogInfoUtils

PV log 是否开启由 DUCC：

```text
content_recall_basic_pv_log_switch
```

控制。开启后 `startLog()` 会创建 `PvLogItem` 并放入 `ContextUtils`。

`FlowProcessor.emitOutputData()` 在 trigger 节点且配置 `needLogTrigger=true` 时，会异步记录当前 emit 的 triggerKey 列表。

## BizCounterLogUtils

业务计数日志是否开启由 DUCC：

```text
content_recall_basic_biz_counter_log_switch
```

控制。

`FlowProcessor.reportNodeCountPFinder()` 在 `ProcessorType.RECALL` 节点上调用：

```text
BizCounterLogUtils.logRecallOutputCount(matchName, vertexName, outputCount)
```

merge 类节点还会记录 merge 后各 matchName 的剩余数量或列表。

## 注意事项

- trace debug 只由请求中的字符串 `"true"` 开启；布尔 true 是否可用要看上游请求参数如何进入 context。
- `RequestUtils.getProcessContextValue()` 的点号读取只支持一层 Map。
- 监控 count 使用 elapsedTime 口径上报，看图表时不要误读为真实耗时。
- PV log 和业务计数 log 都受 DUCC 开关控制，配置没开时调用基本是 no-op。
