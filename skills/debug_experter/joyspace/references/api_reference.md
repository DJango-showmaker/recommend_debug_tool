# JoySpace API 参考（合一）

调用前：`source` 本 skill 目录 `.env`，执行 [env.md](env.md) 鉴权片段。

## 接口索引

| 接口 | 路径 | 主要身份 |
|------|------|----------|
| appAccessToken | `/open-api/auth/v1/app_access_token` | appKey/secret |
| teamAccessToken | `/open-api/auth/v1/team_access_token` | openTeamId |
| getOpenUserInfoInner | `/open-api/custom/v1/getOpenUserInfoInner` | ERP + 租户 teamId |
| getFileListOfFolder | `/open-api/suite/v1/joyspace/getFileListOfFolder` | openUserId + 空间 teamId |
| getFolderList | `/open-api/suite/v1/joyspace/getFolderList` | openUserId + 空间 teamId |
| getLocation | `/open-api/suite/v1/joyspace/getLocation` | openUserId |
| createFolder | `/open-api/suite/v1/joyspace/createFolder` | openUserId |
| getPageInfos | `/open-api/suite/v1/joyspace/getPageInfos` | openUserId |
| getMdPageContent | `/open-api/suite/v1/joyspace/getMdPageContent` | user.erp + tenantCode |
| createPage | `/open-api/suite/v1/joyspace/createPage` | openUserId |

Base：`https://openme.jd.com`（内网 `http://openme.jd.local`）；Header：`x-stage: PROD|PRE`，`Content-Type: application/json; charset=utf-8`。

## 1. 环境变量与 URL

见 [env.md](env.md)。非敏感示例：空间 `g6MceMZstDEuxCfOYapiQ`，商详文件夹 `RxZhjcLaqtlujKbP0Kyk`，根目录 `root`。

```
https://joyspace.jd.com/teams/{teamId}/{folderId}
https://joyspace.jd.com/pages/{pageId}
```

| 字段 | 说明 |
|------|------|
| 租户 `00046419` | 仅 getOpenUserInfoInner |
| `JOYSPACE_OPEN_TEAM_ID` | openTeamId |
| body `teamId` | JoySpace 空间 id |

## 2. 鉴权

见 env.md 片段。`getOpenUserInfoInner` Body：`userId`（小写 ERP）、`teamId`（租户）、`appKey`。

## 3. 目录与文件夹

### 3.1 getFileListOfFolder — 列文档（一层）

| 字段 | 必填 | 说明 |
|------|------|------|
| openUserId / openTeamId / scene | Y | |
| teamId | Y | 空间 id；私人 `root` |
| folderId | Y | 文件夹 id；根 `root` |
| start / length | N | 分页；`total` **不准确** |

仅一层；超 2000 项后为空。返回 `data.pages[]`，`id` 即 pageId。

```bash
FOLDER_ID="RxZhjcLaqtlujKbP0Kyk"
curl -sS -X POST "$BASE/open-api/suite/v1/joyspace/getFileListOfFolder" \
  -H "Content-Type: application/json; charset=utf-8" -H "x-stage: $STAGE" \
  -H "authorization: Bearer $TEAM_TOKEN" \
  -d "{\"openUserId\":\"$JOYSPACE_OPEN_USER_ID\",\"openTeamId\":\"$JOYSPACE_OPEN_TEAM_ID\",\"teamId\":\"${JOYSPACE_TEAM_ID}\",\"folderId\":\"$FOLDER_ID\",\"scene\":\"$JOYSPACE_SCENE\",\"start\":0,\"length\":20}" \
  | python3 -m json.tool
```

### 3.2 getFolderList — 列子文件夹（一层）

| 字段 | 必填 | 说明 |
|------|------|------|
| teamId / folderId | Y | 同 3.1 |
| creators / sort | N | 见官方文档 |

**不含文档**；最多约 2000。返回 `data` 数组。

```bash
curl -sS -X POST "$BASE/open-api/suite/v1/joyspace/getFolderList" \
  -H "Content-Type: application/json; charset=utf-8" -H "x-stage: $STAGE" \
  -H "authorization: Bearer $TEAM_TOKEN" \
  -d "{\"openUserId\":\"$JOYSPACE_OPEN_USER_ID\",\"openTeamId\":\"$JOYSPACE_OPEN_TEAM_ID\",\"teamId\":\"${JOYSPACE_TEAM_ID}\",\"folderId\":\"$FOLDER_ID\",\"scene\":\"$JOYSPACE_SCENE\"}" \
  | python3 -m json.tool
```

### 3.3 getLocation — 文档路径

必填：`pageId`。返回 `data.locations[]`（`bizType`：2 空间、4 文件夹、1 文档）。

```bash
PAGE_ID="{PAGE_ID}"
curl -sS -X POST "$BASE/open-api/suite/v1/joyspace/getLocation" \
  -H "Content-Type: application/json; charset=utf-8" -H "x-stage: $STAGE" \
  -H "authorization: Bearer $TEAM_TOKEN" \
  -d "{\"openUserId\":\"$JOYSPACE_OPEN_USER_ID\",\"openTeamId\":\"$JOYSPACE_OPEN_TEAM_ID\",\"pageId\":\"$PAGE_ID\",\"scene\":\"$JOYSPACE_SCENE\"}" \
  | python3 -m json.tool
```

### 3.4 createFolder — 新建文件夹（写）

| 字段 | 必填 | 说明 |
|------|------|------|
| teamId / parent / name | N | 默认私人空间、根目录、`New Folder` |

`500010`：目录下资源超约 2000。

```bash
PARENT_ID="RxZhjcLaqtlujKbP0Kyk"
FOLDER_NAME="新文件夹"
curl -sS -X POST "$BASE/open-api/suite/v1/joyspace/createFolder" \
  -H "Content-Type: application/json; charset=utf-8" -H "x-stage: $STAGE" \
  -H "authorization: Bearer $TEAM_TOKEN" \
  -d "{\"openUserId\":\"$JOYSPACE_OPEN_USER_ID\",\"openTeamId\":\"$JOYSPACE_OPEN_TEAM_ID\",\"teamId\":\"${JOYSPACE_TEAM_ID}\",\"parent\":\"$PARENT_ID\",\"name\":\"$FOLDER_NAME\",\"scene\":\"$JOYSPACE_SCENE\"}" \
  | python3 -m json.tool
```

## 4. 读文档

### 4.1 getPageInfos — 元信息

`pageIds` 最多 20。返回 `data[]`。

```bash
curl -sS -X POST "$BASE/open-api/suite/v1/joyspace/getPageInfos" \
  -H "Content-Type: application/json; charset=utf-8" -H "x-stage: $STAGE" \
  -H "authorization: Bearer $TEAM_TOKEN" \
  -d "{\"openUserId\":\"$JOYSPACE_OPEN_USER_ID\",\"openTeamId\":\"$JOYSPACE_OPEN_TEAM_ID\",\"pageIds\":[\"$PAGE_ID\"],\"scene\":\"$JOYSPACE_SCENE\",\"needCountData\":false}" \
  | python3 -m json.tool
```

### 4.2 getMdPageContent — 全文 MD

身份：`user.erp` = `JOYSPACE_DEFAULT_ERP`，`tenantCode` = `JOYSPACE_TENANT_CODE`。**不需要** openUserId。

支持 pageType **13**（普通）、**15**（会议）。`data` 为 JSON **字符串**，需二次 `json.loads`；普通文档取 `["default"]["content"]`。

```bash
ERP="${JOYSPACE_DEFAULT_ERP:?set JOYSPACE_DEFAULT_ERP}"
curl -sS -X POST "$BASE/open-api/suite/v1/joyspace/getMdPageContent" \
  -H "Content-Type: application/json; charset=utf-8" -H "x-stage: $STAGE" \
  -H "authorization: Bearer $TEAM_TOKEN" \
  -d "{\"user\":{\"erp\":\"$ERP\",\"tenantCode\":\"${JOYSPACE_TENANT_CODE:-CN.JD.GROUP}\"},\"pageId\":\"$PAGE_ID\",\"scene\":\"$JOYSPACE_SCENE\"}" \
  | python3 -m json.tool
```

快捷方式下文档可传 `parentId`（最顶层快捷方式 id）。

## 5. createPage — 新建文档（写）

| 字段 | 说明 |
|------|------|
| teamId / folderId | 默认私人空间、根目录 |
| pageType | 默认 13 |
| contentType | `markdown` / `plain` / `slate` |
| content | JSON 字符串 |

markdown 示例：`"[{\"value\":\"# 标题\\n\\n段落。\",\"options\":{}}]"`。表格/多维表/PPT/Word 不支持带 content 创建。

```bash
TITLE="文档标题"
CONTENT=$(python3 -c "import json; print(json.dumps(json.dumps([{'value':'# '"$TITLE"'\n\n正文。','options':{}}])))")
curl -sS -X POST "$BASE/open-api/suite/v1/joyspace/createPage" \
  -H "Content-Type: application/json; charset=utf-8" -H "x-stage: $STAGE" \
  -H "authorization: Bearer $TEAM_TOKEN" \
  -d "{\"openUserId\":\"$JOYSPACE_OPEN_USER_ID\",\"openTeamId\":\"$JOYSPACE_OPEN_TEAM_ID\",\"teamId\":\"${JOYSPACE_TEAM_ID}\",\"folderId\":\"$FOLDER_ID\",\"pageType\":13,\"title\":\"$TITLE\",\"contentType\":\"markdown\",\"content\":$CONTENT,\"scene\":\"$JOYSPACE_SCENE\"}" \
  | python3 -m json.tool
```

成功 `data.id` 为 pageId，`data.url` 可打开。

## 6. pageType 速查

| 值 | 类型 | getMdPageContent |
|----|------|------------------|
| 13 | 文档 | ✅ |
| 15 | 会议 | ✅ |
| 18 | 表格 | ❌ |

## 7. 常见错误

| code | msg |
|------|-----|
| 500010 | 下一层级资源数量超出上限 |
| 99990128 | 无权限操作 |
| 99990142 | 应用未经用户授权 |
| 99990123 | 未知错误（ERP 无效） |

## 8. MCP Header 对照

| MCP | 开放平台 |
|-----|----------|
| x-app-key | appKey |
| x-app-secret | appSecret |
| x-open-team-id | openTeamId |
| x-team-id | 租户 00046419 |
| x-joyspace-team-id | body teamId |
| x-joyspace-scene | scene |

---

作者：pzl
