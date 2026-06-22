---
name: badcase-joyspace-output
description: Badcase排查产出 — 每次在Joyspace目录创建排查文档
metadata:
  type: project
---

## 目录

- **URL**: `https://joyspace.jd.com/teams/g6MceMZstDEuxCfOYapiQ/YPaXgiDbgrnfmZebUIka`
- **teamId**: `g6MceMZstDEuxCfOYapiQ`
- **folderId**: `YPaXgiDbgrnfmZebUIka`

## 流程

每次 badcase 排查完成后:
1. 用 joyspace skill 的 `createPage` 在目录下创建新文档
2. 文档标题: `[日期] 问题简述`
3. 写入排查经过 + 根因 + 修复方案
4. 返回文档链接

## 创建文档 API

```bash
createPage: teamId=g6MceMZstDEuxCfOYapiQ
           folderId=YPaXgiDbgrnfmZebUIka
           pageType=13, contentType=markdown
```

## 文档模板

```markdown
# [日期] 问题标题

## 问题描述
- 用户: xxx
- 场景: xxx (bizId/BPC)
- 现象: xxx

## 排查过程
1. casLog 查询: ...
2. algoTraceLog 分析: ...
3. recallLog 排查: ...

## 根因
xxx

## 修复方案
xxx

## 验证
xxx
```
