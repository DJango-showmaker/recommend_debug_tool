---
name: todo-joyspace-auth
description: TODO - Joyspace 鉴权失败(99990137)，待处理
metadata:
  type: project
---

## 问题

Joyspace Open API 鉴权失败，code=99990137（应用服务异常），公网+内网均不可用。

## 待读取

- DUCC 中间件文档：`https://joyspace.jd.com/pages/UTUus2oJIzoI5zyDUjjy`

## 可能原因

1. APP_KEY/APP_SECRET 不匹配
2. 开放平台应用未激活
3. scene `JDRContentRecommendCodeGeneration` 未授权
4. 应用归属人不是 zhangkun38

**How to apply:** 解决鉴权后，用 joyspace skill 的 `getMdPageContent` 读取 DUCC 文档全文。
