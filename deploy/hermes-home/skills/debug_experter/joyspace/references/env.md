# JoySpace 环境变量

鉴权与敏感配置**不要写入 SKILL、不要上传到 caskills Registry、不要提交 Git**。在本 skill 目录复制 `.env.example` 为 `.env` 后填入真实值，调用前 `source`。

## 必填（鉴权）

| 变量 | 说明 |
|------|------|
| `JOYSPACE_APP_KEY` | 开放平台应用 AppKey |
| `JOYSPACE_APP_SECRET` | 开放平台应用 AppSecret |
| `JOYSPACE_OPEN_TEAM_ID` | 开放 teamId |
| `JOYSPACE_SCENE` | 业务 scene（须审批，如 `JDRContentRecommendCodeGeneration`） |

## 可选

| 变量 | 默认 | 说明 |
|------|------|------|
| `JOYSPACE_OPENME_BASE` | `https://openme.jd.com` | 内网 `http://openme.jd.local` |
| `JOYSPACE_OPENME_STAGE` | `PROD` | `PRE` 预发 |
| `JOYSPACE_DEFAULT_ERP` | — | 小写 ERP；`getMdPageContent` 的 `user.erp` |
| `JOYSPACE_TENANT_CODE` | `CN.JD.GROUP` | 京东用户 tenantCode |
| `JOYSPACE_TENANT_TEAM_ID` | `00046419` | getOpenUserInfoInner 租户 teamId |
| `JOYSPACE_TEAM_ID` | — | JoySpace **空间** id |
| `JOYSPACE_OPEN_USER_ID` | — | 可选缓存；未设则 getOpenUserInfoInner 换取 |

## 加载

```bash
cd docs/agent-skills/joyspace
cp .env.example .env
set -a && source .env && set +a
```

## 鉴权公共片段

```bash
: "${JOYSPACE_APP_KEY:?set JOYSPACE_APP_KEY}"
: "${JOYSPACE_APP_SECRET:?set JOYSPACE_APP_SECRET}"
: "${JOYSPACE_OPEN_TEAM_ID:?set JOYSPACE_OPEN_TEAM_ID}"
: "${JOYSPACE_SCENE:?set JOYSPACE_SCENE}"

BASE="${JOYSPACE_OPENME_BASE:-https://openme.jd.com}"
STAGE="${JOYSPACE_OPENME_STAGE:-PROD}"

APP_TOKEN=$(curl -sS -X POST "$BASE/open-api/auth/v1/app_access_token" \
  -H "Content-Type: application/json; charset=utf-8" -H "x-stage: $STAGE" \
  -d "{\"appKey\":\"$JOYSPACE_APP_KEY\",\"appSecret\":\"$JOYSPACE_APP_SECRET\"}" \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['data']['appAccessToken'])")

TEAM_TOKEN=$(curl -sS -X POST "$BASE/open-api/auth/v1/team_access_token" \
  -H "Content-Type: application/json; charset=utf-8" -H "x-stage: $STAGE" \
  -d "{\"appAccessToken\":\"$APP_TOKEN\",\"openTeamId\":\"$JOYSPACE_OPEN_TEAM_ID\"}" \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['data']['teamAccessToken'])")
```

## openUserId

以下接口需要 `openUserId`：`getPageInfos`、`getFileListOfFolder`、`getFolderList`、`getLocation`、`createFolder`、`createPage`。

```bash
if [ -z "${JOYSPACE_OPEN_USER_ID:-}" ]; then
  ERP="${JOYSPACE_DEFAULT_ERP:?set JOYSPACE_DEFAULT_ERP}"
  TENANT="${JOYSPACE_TENANT_TEAM_ID:-00046419}"
  JOYSPACE_OPEN_USER_ID=$(curl -sS -X POST "$BASE/open-api/custom/v1/getOpenUserInfoInner" \
    -H "Content-Type: application/json; charset=utf-8" -H "x-stage: $STAGE" \
    -H "Authorization: Bearer $TEAM_TOKEN" \
    -d "{\"getOpenUserInfo\":{\"userId\":\"$ERP\",\"teamId\":\"$TENANT\",\"appKey\":\"$JOYSPACE_APP_KEY\"}}" \
    | python3 -c "import sys,json; print(json.load(sys.stdin)['data']['getOpenUserInfoRespDto']['openUserId'])")
fi
```

---

作者：pzl
