# Recall Basic Graph HTTP API Reference

Base URL:

```text
http://recall-basic-graph.jd.local
```

Source files:

- `src/main/java/com/jd/gie/content/recall/basic/api/DagDebugController.java`
- `src/main/java/com/jd/gie/content/recall/basic/model/data/DagDebugRequest.java`
- `src/main/java/com/jd/gie/content/recall/basic/model/data/DagFullConfigRequest.java`
- `src/main/java/com/jd/gie/content/recall/basic/model/data/DagDebugResponse.java`
- `src/main/java/com/jd/gie/content/recall/basic/model/data/DagFullConfigResponse.java`
- `src/main/java/com/jd/gie/content/recall/basic/model/data/DagGraphVisualResponse.java`

## POST /api/dag-debug/full-config

Use this to load a graph by biz name from the deployed service and expand string options into full config where possible.

Request fields:

- `biz`: graph biz name. The service adds the configured `biz-` prefix if it is missing.
- `version`: optional graph version. Defaults to `graph.version`, currently `1.0.0` by default.
- `graphJson`: optional graph JSON object or JSON string. If present, it takes priority over `biz`.

Example by biz:

```bash
curl -sL -X POST 'http://recall-basic-graph.jd.local/api/dag-debug/full-config' \
  -H 'Content-Type: application/json' \
  --data '{"biz":"navi_sku_product_world"}'
```

Example with explicit version:

```bash
curl -sL -X POST 'http://recall-basic-graph.jd.local/api/dag-debug/full-config' \
  -H 'Content-Type: application/json' \
  --data '{"biz":"navi_sku_product_world","version":"1.0.0"}'
```

Successful response fields:

- `success`: `true`
- `graphName`: resolved graph name, for example `biz-navi_sku_product_world`
- `graphVersion`: graph version
- `graphJson`: pretty-printed graph JSON string
- `warnings`: option expansion warnings, often empty
- `errorMessage`: null on success
- `stackTrace`: null on success

Notes:

- `graphJson` must contain top-level `name`, `version`, and array `processors`.
- For normal processors, a textual `option` is treated as a DUCC key and may be replaced by the loaded map. The original key is recorded as `duccKey`, and `optionKind` records how the option was interpreted.
- For path selector or condition processors, the service may resolve a textual `option` into `conditionExpression`.

## POST /api/dag-debug/visualize

Use this to convert a graph JSON into nodes and edges for DAG visualization.

Request fields:

- `graphJson`: required graph JSON object or JSON string.
- `inputNode`: optional input data node. Defaults to `request`.
- `requestJson`: ignored by visualization.
- `resultNode`: ignored by visualization.

Example:

```bash
curl -sL -X POST 'http://recall-basic-graph.jd.local/api/dag-debug/visualize' \
  -H 'Content-Type: application/json' \
  --data '{"graphJson":{...},"inputNode":"request"}'
```

Successful response fields:

- `success`: `true`
- `graphName`
- `graphVersion`
- `nodes`: visual data nodes and processor nodes
- `edges`: visual dependency and emit edges
- `errorMessage`: null on success
- `stackTrace`: null on success

Node fields include:

- `id`, `name`, `type`
- `opClassName`, `option`, `duccKey`, `optionKind`, `conditionExpression`
- `conditionNode`, `pathSelector`, `conditionSignal`
- `depends`, `emits`
- layout coordinates `layer`, `x`, `y`

Edge fields include:

- `id`, `source`, `target`, `label`
- `dataName`, `direction`
- `condition`, `conditional`

## POST /api/dag-debug/execute

Use this to execute a graph with a debug request payload and return the selected result node plus trace logs.

Request fields:

- `graphJson`: required graph JSON object or JSON string.
- `requestJson`: required request JSON object or JSON string.
- `inputNode`: optional input node. Defaults to `request`.
- `resultNode`: optional result node. Defaults to `basic_recall_result`.

Example:

```bash
curl -sL -X POST 'http://recall-basic-graph.jd.local/api/dag-debug/execute' \
  -H 'Content-Type: application/json' \
  --data '{
    "graphJson": {...},
    "requestJson": {
      "params": {
        "extRecallParam": {
          "requestTimeOut": 10000
        }
      }
    },
    "inputNode": "request",
    "resultNode": "basic_recall_result"
  }'
```

Successful response fields:

- `success`: `true`
- `graphName`
- `graphVersion`
- `result`: data extracted from the graph result payload
- `traceLogs`: trace log rows
- `errorMessage`: null on success
- `stackTrace`: null on success

Execution notes:

- The service injects `graphId`, `bizId`, `debug`, `isDebug`, `inputNode`, `resultNode`, and a generated request id if one is missing.
- Timeout is read from `requestJson.params.extRecallParam.requestTimeOut`; if missing or invalid, the default is 10000 ms.
- The graph JSON must include valid processor `opClassName` values that are loadable by the service.

## Error Handling

Most service-side validation and execution errors are returned as JSON rather than non-200 HTTP responses:

```json
{
  "success": false,
  "errorMessage": "graphJson is required",
  "stackTrace": "..."
}
```

For every call, inspect:

- HTTP status and connectivity errors first.
- JSON `success` second.
- `warnings` for `full-config` even when `success` is true.
