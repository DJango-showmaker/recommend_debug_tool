# Utils 文档索引

这些文档解释 processor 共用的底座逻辑。

如果只看某个 processor 类，经常会漏掉父类、invoker 或 util 中的真实行为；尤其是过滤、merge、adapter、JimDB key/value 规则和可疑实现点。

## 建议顺序

1. [`Utils覆盖清单`](Utils覆盖清单.md)
2. [`框架日志与监控Utils`](框架日志与监控Utils.md)
3. [`参数解析与模板Utils`](参数解析与模板Utils.md)
4. [`CommonRecallConfig与JimDB约定`](CommonRecallConfig与JimDB约定.md)
5. [`JimDB解析与召回后处理Utils`](JimDB解析与召回后处理Utils.md)
6. [`过滤模型说明`](过滤模型说明.md)
7. [`Merge与Adapter契约`](Merge与Adapter契约.md)
8. [`输出转写Utils`](输出转写Utils.md)
9. [`代码行为疑点清单`](代码行为疑点清单.md)

## 相关目录

- [`../README.md`](../README.md)：文档总入口。
- [`../系统结构图.md`](../系统结构图.md)：processor / invoker / utils 分层图。
- [`../配置字段索引.md`](../配置字段索引.md)：按字段名反查生效点。
- [`../invokers/README.md`](../invokers/README.md)：多个 processor 共用的外部调用和后处理规则。
- [`../processors/README.md`](../processors/README.md)：具体 processor 文档入口。
- [`../撰写规范.md`](../撰写规范.md)：后续继续补文档时使用的写作规范。
