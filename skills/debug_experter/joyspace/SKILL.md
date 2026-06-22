---
name: joyspace
description: JD ME JoySpace open APIs via curl auth folder list read MD create page create folder getLocation. Use for joyspace.jd.com docs team folders metadata full text. Secrets in .env only.
---

# JoySpace 开放平台 Skill（合一）

## Purpose

通过京 ME 开放平台直连 JoySpace，**一个 skill 覆盖全部已对接接口**。不依赖 MCP；鉴权见 [references/env.md](references/env.md)（`.env.example` → `.env`，勿提交密钥）。

| 分类 | 接口 |
|------|------|
| 鉴权 | `app_access_token`、`team_access_token`、`getOpenUserInfoInner` |
| 目录 / 文件夹 | `getFileListOfFolder`（列文档）、`getFolderList`（列子文件夹）、`getLocation`、`createFolder` |
| 读文档 | `getPageInfos`（元信息）、`getMdPageContent`（全文 MD） |
| 写文档 | `createPage` |

接口细节与 curl → [references/api_reference.md](references/api_reference.md)。

## When to Use

- 解析 `https://joyspace.jd.com/pages/{pageId}` 或 `/teams/{teamId}/{folderId}`
- 列文件夹下**文档**或**子文件夹**、查文档路径
- 读标题/摘要/权限或**完整 MD 正文**
- 新建文件夹或新建文档（写操作需用户确认）

## Workflow

### 1. 环境变量（每次会话）

```bash
cd docs/agent-skills/joyspace
cp .env.example .env   # 首次
set -a && source .env && set +a
# 执行 env.md 鉴权片段 → TEAM_TOKEN；需要时 → JOYSPACE_OPEN_USER_ID
```

### 2. URL 解析

| URL | 用途 |
|-----|------|
| `/teams/{teamId}/{folderId}` | `teamId` = JoySpace 空间 id；`folderId` = 文件夹 id |
| `/pages/{pageId}` | 文档 id |

商详示例：空间 `g6MceMZstDEuxCfOYapiQ`，文件夹 `RxZhjcLaqtlujKbP0Kyk`。

### 3. 按场景选接口

**目录浏览**

| 需求 | 接口 |
|------|------|
| 列当前文件夹下**文档** | `getFileListOfFolder` |
| 列当前文件夹下**子文件夹** | `getFolderList` |
| 文档在哪个空间/文件夹 | `getLocation` |
| **新建文件夹** | `createFolder`（写） |

**文档**

| 需求 | 接口 | 身份 |
|------|------|------|
| 标题、权限、摘要 | `getPageInfos` | `openUserId` |
| 全文 MD | `getMdPageContent` | `user.erp` + `tenantCode` |
| **新建文档** | `createPage`（写） | `openUserId` |

### 4. 典型链路

```
getFolderList / getFileListOfFolder → pageId
  → getPageInfos（元信息）或 getMdPageContent（正文）
createFolder → createPage（在同一 parent/folderId 下）
```

### 5. 三个「team」字段

| 字段 | 含义 |
|------|------|
| 租户 `teamId` `00046419` | 仅 `getOpenUserInfoInner` |
| `openTeamId` | env `JOYSPACE_OPEN_TEAM_ID` |
| body `teamId` | JoySpace **空间** id；私人空间 `root` |

`JOYSPACE_DEFAULT_ERP`：小写 ERP（如服务账号 `org.content.rec1`）；勿把 ERP 当 `openUserId`。

## 常见错误

| code | msg | 处理 |
|------|-----|------|
| 1010017 | Open Team Token 无效 | 重新鉴权 |
| 500010 | 下一层级资源数量超出上限 | 目录项超约 2000 |
| 99990128 | 无权限操作 | scene 未开通 API 或无空间权限 |
| 99990142 | 应用未经用户授权 | 用户授权 / 正确 ERP |
| 99990123 | 未知错误 | ERP 无效（如机器人名当 userId） |
| 99990124 | 参数缺失 | 对照 api_reference |

## 写操作

`createFolder`、`createPage` 为写操作：未明确要求时不要自动调用。

## Resources

- [references/env.md](references/env.md)
- [references/api_reference.md](references/api_reference.md)

---

作者：pzl
