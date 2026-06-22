---
name: screenshot-scene-matching-rule
description: 截图场景匹配规则 — 自动匹配样本库，直接给出结论，不等确认
metadata:
  type: feedback
---

## 规则

当用户提供截图排查问题时，自动与 `references/screenshot_debug_flow.md` 的样本库进行图片相似度匹配，直接给出场景结论并继续排查。不需要和用户确认场景判断。

**Why:** 图片匹配有客观的相似度数据支撑，用户确认是多余的步骤。如果判断错误，用户会主动纠正。
**How to apply:** 
1. 用 Python PIL 对比当前截图与样本库中每张图片的 MSE + 直方图相关性
2. 选择最相似的样本，直接输出场景结论
3. 继续走 casLog 查询流程，不要停下来问用户"对不对"
