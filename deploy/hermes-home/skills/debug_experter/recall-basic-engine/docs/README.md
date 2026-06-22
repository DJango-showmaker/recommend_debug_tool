# Recall Basic Engine 文档入口

本目录按“先看链路，再看节点，再看公共机制”的顺序组织。

## 推荐阅读顺序

1. [`系统结构图`](系统结构图.md)：先建立 processor、invoker、utils 和外部服务的关系。
2. [`processors/执行框架总览`](processors/执行框架总览.md)：理解图执行、option 解析、空输出和异常兜底。
3. [`processors/召回阶段总览`](processors/召回阶段总览.md)：从业务阶段理解召回链路。
4. [`processors/按阶段索引`](processors/按阶段索引.md)：按上下文、trigger、recall、富化、merge 找具体节点。
5. [`召回图配置指南`](召回图配置指南.md)：从业务需求、物料、过滤、trigger、recall、merge、adapter 完整设计一张图。
6. [`召回图完整模板`](召回图完整模板.md)：用一张可裁剪的完整 DAG 骨架开始配图。
7. [`线上召回图案例`](线上召回图案例.md)：对照 8 张线上 `full-config` 样本迁移方法论。
8. [`配置字段索引`](配置字段索引.md)：按字段名反查生效节点和公共机制。
9. [`典型链路配置示例`](典型链路配置示例.md)：看最小图配置片段。
10. [`processors/README`](processors/README.md)、[`invokers/README`](invokers/README.md)、[`utils/README`](utils/README.md)：进入完整索引。

## 目录分工

| 目录 | 用途 |
| --- | --- |
| [`processors`](processors/README.md) | 每个 `FlowProcessor` 节点的输入、输出、option 和真实执行行为 |
| [`invokers`](invokers/README.md) | 多个 processor 共用的外部调用、返回解析、过滤、截断和缓存行为 |
| [`utils`](utils/README.md) | 公共参数解析、日志监控、JimDB 解析、过滤、merge 和 adapter 约定 |
| [`graph-examples`](graph-examples/analysis/README.md) | 线上图 `full-config` 脱敏样本、纯图 JSON、节点表和总体统计 |
| [`archive`](archive/README.md) | 当前源码中未找到同名实现的历史/待核实文档 |

## 维护工具

运行下面命令检查文档是否和当前 Java 源码保持一致：

```bash
python3 scripts/check-docs-coverage.py
```

该脚本会检查 processor 文档覆盖、invoker / utils 边界清单和 Markdown 相对链接。

运行下面命令从 `docs/graph-examples/full-config/*.response.json` 重新生成脱敏图样本和分析表：

```bash
python3 scripts/analyze-graph-examples.py
```

该脚本会递归脱敏 `token` / `password` / `secret` 等敏感键，并生成 `graph-examples/graphs` 和 `graph-examples/analysis`。
