#!/usr/bin/env python3
"""
BPC-CCT 配置后处理 - 合并流量数据

将生成的 BPC-CCT 配置 JSON 与接入层服务器流量数据合并，
标注每个 BPC 点位的访问量和服务集群。

使用方式：
    python scripts/bpc_cct/process_traffic.py \\
        -i bpc_cct_config.json \\
        -t traffic.txt \\
        -o bpc_cct_with_traffic.json

输入格式 (traffic.txt)：
    BPC-20250221-0101 817641
    BPC-20250221-1101 786817
    ...

输出：在原配置基础上增加 cnt、server、bpc 字段

TODO: 后续接入按 BPC 查询流量的 API 后，增加 --fetch-traffic 选项，
      自动拉取流量数据替代手动提供文件。
"""
import json
import argparse
import logging
from pathlib import Path
from typing import List, Dict, Any, Tuple

logger = logging.getLogger(__name__)


# ---------------------------------------------------------------------------
# 文本解析
# ---------------------------------------------------------------------------

def parse_traffic_text(text: str) -> List[Tuple[str, str]]:
    """
    解析流量文本，每行格式: BPC-xxx <访问量>

    Args:
        text: 原始流量文本，多行，空格分隔

    Returns:
        [(bpc, count), ...]
    """
    result = []
    for line in text.strip().split("\n"):
        parts = line.strip().split()
        if len(parts) == 2:
            result.append((parts[0], parts[1]))
    return result


def parse_traffic_file(file_path: str) -> List[Tuple[str, str]]:
    """
    从文件读取流量数据

    Args:
        file_path: 流量文件路径

    Returns:
        [(bpc, count), ...]
    """
    with open(file_path, "r", encoding="utf-8") as f:
        return parse_traffic_text(f.read())


# ---------------------------------------------------------------------------
# JSON I/O
# ---------------------------------------------------------------------------

def load_json_data(file_path: str) -> Dict[str, Any]:
    """
    加载 JSON 文件

    Args:
        file_path: JSON 文件路径

    Returns:
        解析后的 dict
    """
    path = Path(file_path)
    if not path.exists():
        raise FileNotFoundError(f"文件不存在: {file_path}")

    with open(path, "r", encoding="utf-8") as f:
        data = json.load(f)

    logger.info("加载 JSON: %s (%d 条)", file_path, len(data))
    return data


def save_json_data(data: list, file_path: str) -> None:
    """
    保存 JSON 到文件

    Args:
        data: 要保存的数据
        file_path: 输出路径
    """
    path = Path(file_path)
    path.parent.mkdir(parents=True, exist_ok=True)

    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)

    logger.info("已保存: %s (%d 条)", file_path, len(data))


# ---------------------------------------------------------------------------
# 合并逻辑
# ---------------------------------------------------------------------------

def merge_traffic_data(
    json_obj: Dict[str, Any],
    traffic_parts: List[List[Tuple[str, str]]],
    server_names: List[str],
) -> List[Dict[str, Any]]:
    """
    将流量数据合并到 JSON 配置中

    Args:
        json_obj: BPC 配置 {bpc: config}
        traffic_parts: 多组流量数据 [[(bpc, count), ...], ...]
        server_names: 每组流量对应的服务器名

    Returns:
        [{配置 + cnt + server + bpc}, ...]
    """
    # 构建 BPC → {cnt, server} 映射
    bpc_traffic_map: Dict[str, Dict[str, str]] = {}

    for server_name, traffic_list in zip(server_names, traffic_parts):
        for bpc, cnt in traffic_list:
            bpc_traffic_map[bpc] = {
                "cnt": cnt,
                "server": server_name,
            }

    # 合并
    result = []
    for bpc, obj in json_obj.items():
        if bpc in bpc_traffic_map:
            obj = dict(obj)  # 不修改原始数据
            obj["cnt"] = bpc_traffic_map[bpc]["cnt"]
            obj["server"] = bpc_traffic_map[bpc]["server"]
            obj["bpc"] = bpc
            result.append(obj)

    logger.info("合并完成: %d 个 BPC 有流量数据", len(result))
    return result


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------

def main():
    parser = argparse.ArgumentParser(
        description="将流量数据合并到 BPC-CCT 配置中",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="""
示例:
  # 单服务器流量
  python scripts/bpc_cct/process_traffic.py \\
      -i bpc_cct.json -t traffic.txt -s content-access-service

  # 多服务器流量（按顺序对应）
  python scripts/bpc_cct/process_traffic.py \\
      -i bpc_cct.json \\
      -t access.txt frontpage.txt field.txt \\
      -s content-access-service gateway-frontpage gateway-field \\
      -o result.json
        """,
    )
    parser.add_argument(
        "-i", "--input",
        required=True,
        help="输入的 BPC-CCT 配置 JSON 文件",
    )
    parser.add_argument(
        "-t", "--traffic",
        nargs="+",
        required=True,
        help="流量数据文件路径（一个或多个）",
    )
    parser.add_argument(
        "-s", "--servers",
        nargs="+",
        default=["content-access-service"],
        help="对应的服务器名（与 -t 数量一致）",
    )
    parser.add_argument(
        "-o", "--output",
        default=None,
        help="输出文件路径（默认: <input>_with_traffic.json）",
    )
    parser.add_argument(
        "--debug",
        action="store_true",
        help="开启调试日志",
    )
    args = parser.parse_args()

    # 校验参数
    if len(args.traffic) != len(args.servers):
        parser.error(
            f"-t ({len(args.traffic)}个) 和 -s ({len(args.servers)}个) 数量不一致"
        )

    # 日志
    logging.basicConfig(
        level=logging.DEBUG if args.debug else logging.INFO,
        format="%(asctime)s [%(levelname)s] %(message)s",
        datefmt="%Y-%m-%d %H:%M:%S",
    )

    # 加载配置
    json_obj = load_json_data(args.input)

    # 加载流量数据
    traffic_parts = []
    for tf in args.traffic:
        traffic_parts.append(parse_traffic_file(tf))
        logger.info("流量文件 %s: %d 条", tf, len(traffic_parts[-1]))

    # 合并
    result = merge_traffic_data(json_obj, traffic_parts, args.servers)

    # 输出
    output = args.output or args.input.replace(".json", "_with_traffic.json")
    save_json_data(result, output)

    # 摘要
    total_pv = sum(int(r["cnt"]) for r in result)
    logger.info("=== 摘要 ===")
    logger.info("总 BPC 数: %d, 总 PV: %d", len(result), total_pv)
    for server in args.servers:
        server_count = sum(1 for r in result if r.get("server") == server)
        server_pv = sum(int(r["cnt"]) for r in result if r.get("server") == server)
        logger.info("  %s: %d BPC, %d PV", server, server_count, server_pv)


if __name__ == "__main__":
    main()
