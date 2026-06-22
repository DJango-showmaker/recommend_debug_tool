#!/usr/bin/env python3
"""Analyze downloaded recall graph full-config responses.

The script keeps only sanitized, documentation-friendly artifacts:

- docs/graph-examples/full-config/*.response.json: sanitized full-config responses
- docs/graph-examples/graphs/*.graph.json: sanitized graph JSON objects
- docs/graph-examples/analysis/summary.json: machine-readable summary
- docs/graph-examples/analysis/*.md: per-graph node tables
- docs/graph-examples/analysis/README.md: sample overview
"""

from __future__ import annotations

import json
import re
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any


ROOT = Path(__file__).resolve().parents[1]
FULL_CONFIG_DIR = ROOT / "docs/graph-examples/full-config"
GRAPH_DIR = ROOT / "docs/graph-examples/graphs"
ANALYSIS_DIR = ROOT / "docs/graph-examples/analysis"

SENSITIVE_KEY_PATTERNS = (
    re.compile(r"token", re.I),
    re.compile(r"password", re.I),
    re.compile(r"passwd", re.I),
    re.compile(r"secret", re.I),
    re.compile(r"credential", re.I),
    re.compile(r"cookie", re.I),
    re.compile(r"access[_-]?key", re.I),
    re.compile(r"secret[_-]?key", re.I),
)


def slug_from_response(path: Path) -> str:
    name = path.name
    suffix = ".response.json"
    return name[: -len(suffix)] if name.endswith(suffix) else path.stem


def is_sensitive_key(key: str) -> bool:
    return any(pattern.search(key) for pattern in SENSITIVE_KEY_PATTERNS)


def sanitize(value: Any, parent_key: str | None = None) -> Any:
    if parent_key and is_sensitive_key(parent_key):
        return "__REDACTED__"
    if isinstance(value, dict):
        return {key: sanitize(child, key) for key, child in value.items()}
    if isinstance(value, list):
        return [sanitize(child) for child in value]
    return value


def load_response(path: Path) -> tuple[dict[str, Any], dict[str, Any]]:
    response = json.loads(path.read_text(encoding="utf-8"))
    graph_json = response.get("graphJson")
    if isinstance(graph_json, str):
        graph = json.loads(graph_json)
    elif isinstance(graph_json, dict):
        graph = graph_json
    else:
        graph = {}
    return response, graph


def short_class(op_class_name: str) -> str:
    return op_class_name.rsplit(".", 1)[-1]


def stage_for(op_class_name: str) -> str:
    name = short_class(op_class_name)
    if name in {"RequestAnalysisProcessor", "CommonExposureJimDBFetchProcessor", "ContentExposureJimDBFetchProcessor",
                "VideoNegativeFeedbackRecallProcessor", "BlacklistFetchProcessor", "BotbarParamParseProcessor",
                "CommonConditionProcessor", "ParseExpoFromContextProcessor", "CommonFilterProcessor",
                "MainPageLiveSkuFilterProcessor", "LiveRecallFilterProcessor", "DPBizProcessProcessor",
                "UserEmbFetchProcessor"}:
        return "context/filter"
    if name in {"DefaultGeneralTriggerProcessor", "DefaultContextGeneralTriggerProcessor",
                "DefaultDataGeneralTriggerProcessor", "TriggerFetchProcessor", "CommonUADSTriggerProcessor",
                "LiveFollowCollectTriggerFetchProcessor", "ContextTriggerExtractProcessor",
                "SequenceTriggerFetchProcessor", "UserBehaviorsFetchProcessor",
                "UserVideoBehaviorsFetchProcessor", "UserRealtimeSkuInterest", "UserJimdbInterest",
                "UserInterestMerge", "ConcatMultiTriggersProcessor"}:
        return "trigger"
    if name in {"BasicRecallCommonPriorityMergeProcessor", "GenericMergeProcessor", "MainPageLiveSkuMergeProcessor"}:
        return "merge"
    if name in {"RecallResultAdapterProcessor", "AdaptorResultDimTransProcessor"}:
        return "adapter"
    if name in {"CommonUADSItemAttrProcessor", "MultiSourceItemAttrProcessor", "VideoFeatureFetchProcessor",
                "ESItemAttrProcessor", "BasicRecallItem2TriggerItemProcessor", "ConcatMultiRecallItemsProcessor",
                "CommonRenameProcessor", "WithDependencyProcessor", "WithContextDependencyProcessor",
                "ContextWithDependencyProcessor", "IdentityContextProcessor", "AbstractSimpleDataProcessor",
                "SimpleDocConverterProcessor", "TransformItemAttrProcessor", "FormatTransProcessor"}:
        return "enrich/transform"
    return "recall"


def ref_to_text(ref: dict[str, Any]) -> str:
    text = str(ref.get("to", ""))
    if ref.get("name"):
        text = f"{ref['name']}:{text}"
    if ref.get("on"):
        text = f"{text} [on {ref['on']}]"
    return text


def option_keys(option: Any) -> list[str]:
    if isinstance(option, dict):
        return sorted(option.keys())
    if isinstance(option, str):
        return [option]
    return []


def summarize_graph(slug: str, response: dict[str, Any], graph: dict[str, Any]) -> dict[str, Any]:
    processors = graph.get("processors") or []
    op_counts = Counter(short_class(p.get("opClassName", "")) for p in processors)
    stage_counts = Counter(stage_for(p.get("opClassName", "")) for p in processors)
    option_kind_counts = Counter(p.get("optionKind", "UNSPECIFIED") for p in processors)
    condition_edges = []
    material_fields = defaultdict(set)
    data_sources = set()
    ducc_keys = []
    key_patterns = []
    value_patterns = []
    filter_dimensions = set()
    match_names = set()

    rows = []
    for index, processor in enumerate(processors, 1):
        option = processor.get("option")
        if isinstance(option, dict):
            if option.get("dataSource"):
                data_sources.add(str(option["dataSource"]))
            if option.get("duccKey"):
                ducc_keys.append(str(option["duccKey"]))
            if option.get("keyPattern"):
                key_patterns.append(str(option["keyPattern"]))
            if option.get("valuePattern"):
                value_patterns.append(str(option["valuePattern"]))
            if option.get("dim"):
                filter_dimensions.add(str(option["dim"]))
            if option.get("matchName"):
                match_names.add(str(option["matchName"]))
            if isinstance(option.get("multi_source_item_attr_config"), dict):
                material_fields["multi_source_item_attr_config"].update(option["multi_source_item_attr_config"].keys())
            if isinstance(option.get("uads_item_attr_config"), dict):
                material_fields["uads_item_attr_config"].update(option["uads_item_attr_config"].keys())

        if processor.get("duccKey"):
            ducc_keys.append(str(processor["duccKey"]))
        for ref in processor.get("depends") or []:
            if ref.get("on"):
                condition_edges.append(
                    {
                        "processor": processor.get("id"),
                        "input": ref.get("to"),
                        "condition": ref.get("on"),
                    }
                )

        rows.append(
            {
                "index": index,
                "id": processor.get("id"),
                "opClassName": processor.get("opClassName"),
                "op": short_class(processor.get("opClassName", "")),
                "stage": stage_for(processor.get("opClassName", "")),
                "depends": [ref_to_text(ref) for ref in processor.get("depends") or []],
                "emits": [ref_to_text(ref) for ref in processor.get("emits") or []],
                "optionKind": processor.get("optionKind", "UNSPECIFIED"),
                "duccKey": processor.get("duccKey"),
                "conditionExpression": processor.get("conditionExpression"),
                "optionKeys": option_keys(option),
            }
        )

    return {
        "slug": slug,
        "graphName": response.get("graphName") or graph.get("name"),
        "graphVersion": response.get("graphVersion") or graph.get("version"),
        "processorCount": len(processors),
        "opCounts": dict(sorted(op_counts.items())),
        "stageCounts": dict(sorted(stage_counts.items())),
        "optionKindCounts": dict(sorted(option_kind_counts.items())),
        "conditionEdges": condition_edges,
        "dataSources": sorted(data_sources),
        "duccKeys": sorted(set(ducc_keys)),
        "keyPatterns": sorted(set(key_patterns)),
        "valuePatterns": sorted(set(value_patterns)),
        "filterDimensions": sorted(filter_dimensions),
        "matchNames": sorted(match_names),
        "materialConfigKeys": {key: sorted(values) for key, values in sorted(material_fields.items())},
        "rows": rows,
    }


def write_json(path: Path, value: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def write_response(path: Path, response: dict[str, Any], graph: dict[str, Any]) -> None:
    sanitized_graph_text = json.dumps(graph, ensure_ascii=False, indent=2)
    sanitized_response = {
        key: value for key, value in response.items() if key not in {"graphJson"}
    }
    sanitized_response["graphJson"] = sanitized_graph_text
    ordered = {
        "success": sanitized_response.get("success"),
        "graphName": sanitized_response.get("graphName"),
        "graphVersion": sanitized_response.get("graphVersion"),
        "graphJson": sanitized_response.get("graphJson"),
        "warnings": sanitized_response.get("warnings") or [],
        "errorMessage": sanitized_response.get("errorMessage"),
        "stackTrace": sanitized_response.get("stackTrace"),
    }
    write_json(path, ordered)


def md_table_row(values: list[Any]) -> str:
    escaped = []
    for value in values:
        text = "" if value is None else str(value)
        text = text.replace("\n", "<br>").replace("|", "\\|")
        escaped.append(text)
    return "| " + " | ".join(escaped) + " |"


def write_graph_markdown(summary: dict[str, Any]) -> None:
    lines = [
        f"# {summary['graphName']}",
        "",
        f"- 样本文件：`../full-config/{summary['slug']}.response.json`",
        f"- 纯图文件：`../graphs/{summary['slug']}.graph.json`",
        f"- 图版本：`{summary['graphVersion']}`",
        f"- 节点数：{summary['processorCount']}",
        f"- 阶段分布：{', '.join(f'{k}={v}' for k, v in summary['stageCounts'].items())}",
        f"- optionKind：{', '.join(f'{k}={v}' for k, v in summary['optionKindCounts'].items())}",
        "",
        "## 关键物料",
        "",
        f"- 数据源：{', '.join(f'`{x}`' for x in summary['dataSources']) or '无'}",
        f"- DUCC key：{', '.join(f'`{x}`' for x in summary['duccKeys']) or '无'}",
        f"- 过滤维度：{', '.join(f'`{x}`' for x in summary['filterDimensions']) or '无'}",
        f"- matchName：{', '.join(f'`{x}`' for x in summary['matchNames']) or '无'}",
        "",
    ]
    if summary["conditionEdges"]:
        lines.extend(["## 条件边", ""])
        lines.append(md_table_row(["消费节点", "输入", "条件信号"]))
        lines.append("| --- | --- | --- |")
        for edge in summary["conditionEdges"]:
            lines.append(md_table_row([edge["processor"], edge["input"], edge["condition"]]))
        lines.append("")

    lines.extend(["## 节点表", ""])
    lines.append(md_table_row(["#", "id", "op", "阶段", "depends", "emits", "optionKind", "duccKey"]))
    lines.append("| --- | --- | --- | --- | --- | --- | --- | --- |")
    for row in summary["rows"]:
        lines.append(
            md_table_row(
                [
                    row["index"],
                    row["id"],
                    row["op"],
                    row["stage"],
                    "<br>".join(row["depends"]),
                    "<br>".join(row["emits"]),
                    row["optionKind"],
                    row["duccKey"] or "",
                ]
            )
        )
    lines.append("")
    (ANALYSIS_DIR / f"{summary['slug']}.md").write_text("\n".join(lines), encoding="utf-8")


def write_overview(summaries: list[dict[str, Any]]) -> None:
    total_processors = sum(summary["processorCount"] for summary in summaries)
    op_counts = Counter()
    stage_counts = Counter()
    for summary in summaries:
        op_counts.update(summary["opCounts"])
        stage_counts.update(summary["stageCounts"])

    lines = [
        "# 线上召回图样本分析",
        "",
        "本目录由 `scripts/analyze-graph-examples.py` 从 `../full-config/*.response.json` 生成。",
        "full-config 样本已经递归脱敏，敏感键的值会替换为 `__REDACTED__`。",
        "",
        "## 样本总览",
        "",
        md_table_row(["图", "节点数", "阶段分布", "optionKind", "条件边"]),
        "| --- | --- | --- | --- | --- |",
    ]
    for summary in summaries:
        lines.append(
            md_table_row(
                [
                    f"[{summary['graphName']}]({summary['slug']}.md)",
                    summary["processorCount"],
                    ", ".join(f"{k}={v}" for k, v in summary["stageCounts"].items()),
                    ", ".join(f"{k}={v}" for k, v in summary["optionKindCounts"].items()),
                    len(summary["conditionEdges"]),
                ]
            )
        )
    lines.extend(
        [
            "",
            "## 总体统计",
            "",
            f"- 样本数：{len(summaries)}",
            f"- 节点总数：{total_processors}",
            f"- 阶段总分布：{', '.join(f'{k}={v}' for k, v in sorted(stage_counts.items()))}",
            "",
            "## Processor 出现次数",
            "",
            md_table_row(["Processor", "次数"]),
            "| --- | --- |",
        ]
    )
    for op, count in sorted(op_counts.items(), key=lambda item: (-item[1], item[0])):
        lines.append(md_table_row([op, count]))
    lines.append("")
    (ANALYSIS_DIR / "README.md").write_text("\n".join(lines), encoding="utf-8")


def main() -> int:
    GRAPH_DIR.mkdir(parents=True, exist_ok=True)
    ANALYSIS_DIR.mkdir(parents=True, exist_ok=True)
    summaries = []
    for response_path in sorted(FULL_CONFIG_DIR.glob("*.response.json")):
        slug = slug_from_response(response_path)
        response, graph = load_response(response_path)
        sanitized_response = sanitize(response)
        sanitized_graph = sanitize(graph)
        write_response(response_path, sanitized_response, sanitized_graph)
        write_json(GRAPH_DIR / f"{slug}.graph.json", sanitized_graph)
        summary = summarize_graph(slug, sanitized_response, sanitized_graph)
        summaries.append(summary)
        write_graph_markdown(summary)

    write_json(ANALYSIS_DIR / "summary.json", summaries)
    write_overview(summaries)
    print(f"Analyzed {len(summaries)} graph full-config responses.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
