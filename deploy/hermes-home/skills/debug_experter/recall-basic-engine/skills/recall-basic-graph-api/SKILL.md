---
name: recall-basic-graph-api
description: Use this skill when calling or documenting the recall-basic graph debug HTTP APIs from DagDebugController. It covers the deployed host http://recall-basic-graph.jd.local and the /api/dag-debug/full-config, /api/dag-debug/visualize, and /api/dag-debug/execute endpoints for loading graph config by biz name, enriching graph JSON, visualizing DAG structure, and executing a DAG debug request.
---

# Recall Basic Graph API

## Overview

Use this skill for recall-basic graph debug HTTP calls against:

```text
http://recall-basic-graph.jd.local
```

The source of truth is `src/main/java/com/jd/gie/content/recall/basic/api/DagDebugController.java`. If the controller or model classes changed since this skill was written, inspect the code first and update the reference.

## Workflow

1. Pick the endpoint:
   - Load or enrich an existing graph config: `POST /api/dag-debug/full-config`
   - Convert a graph JSON into visual nodes/edges: `POST /api/dag-debug/visualize`
   - Execute a graph with a debug request: `POST /api/dag-debug/execute`
2. Read `references/api.md` for request fields, response fields, and curl templates.
3. Use `Content-Type: application/json` for every request.
4. Treat HTTP 200 as transport success only. Always check the JSON `success` field; failures usually return `success: false`, `errorMessage`, and `stackTrace`.
5. Do not start a local service for these APIs. The deployed domain is the target unless the user explicitly supplies another host.

## Common Calls

Load the full config for a biz graph:

```bash
curl -sL -X POST 'http://recall-basic-graph.jd.local/api/dag-debug/full-config' \
  -H 'Content-Type: application/json' \
  --data '{"biz":"navi_sku_product_world"}'
```

Visualize a graph after `full-config` returns `graphJson`:

```bash
curl -sL -X POST 'http://recall-basic-graph.jd.local/api/dag-debug/visualize' \
  -H 'Content-Type: application/json' \
  --data '{"graphJson":{...},"inputNode":"request"}'
```

Execute a graph debug request:

```bash
curl -sL -X POST 'http://recall-basic-graph.jd.local/api/dag-debug/execute' \
  -H 'Content-Type: application/json' \
  --data '{"graphJson":{...},"requestJson":{...},"inputNode":"request","resultNode":"basic_recall_result"}'
```

## Resources

- `references/api.md` has the endpoint reference, field details, defaults, and response shapes.
