---
name: todo-bpc-traffic-api
description: TODO - 后续增加 BPC 流量查询接口，完善 process_traffic 步骤
metadata:
  type: project
---

## 待完成

`process_traffic.py` 中的流量数据目前需要手动提供文件（access.txt / frontpage.txt / field.txt）。

后续接入按 BPC 查询流量的接口后，`process_traffic.py` 需要增加自动拉取流量的逻辑。

**Why:** 当前流量数据来源不明（notebook 中硬编码），需要替换为 API 自动获取。
**How to apply:** 提供 API 后，在 `process_traffic.py` 中增加 `--fetch-traffic` 选项，自动按 BPC 查询流量并合并。

## 相关文件
- `scripts/bpc_cct/process_traffic.py` — 流量合并脚本
- `scripts/bpc_cct/generate_config.py` — 主生成脚本
