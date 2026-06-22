#!/usr/bin/env python3
"""
DUCC 配置拉取工具

从 recall-basic-engine 的 DUCC 命名空间拉取任意业务域配置。

使用方式：
    # 拉取 pre 环境
    python ducc_config_loader.py --profile pre

    # 拉取 video 业务域
    python ducc_config_loader.py --profile video

    # 拉取并保存到文件
    python ducc_config_loader.py --profile pre -o pre_config.json

    # 列出所有可用业务域
    python ducc_config_loader.py --list-profiles

支持的业务域：
    pre, prod, video, rag, mainpage, live_channel, float_banner, dianping
"""

import argparse
import json
import logging
import sys
from typing import Dict

import requests

logger = logging.getLogger(__name__)

# ---------------------------------------------------------------------------
# 配置常量
# ---------------------------------------------------------------------------

DUCC_BASE_URL = "http://longpolling.ducc.jd.local/v1/namespace/recall-basic-engine"
CONFIG_PATH = "config/application_config/profiles"
DEFAULT_TOKEN = "7fd8505fbe2048f7b0c22e0d0fa39332"
DEFAULT_LONG_POLLING = "60000"

KNOWN_PROFILES = [
    "pre",
    "prod",
    "mainpage_prod",
    "video_prod",
    "rag_prod",
    "live_channel_prod",
    "float_banner_prod",
    "dianping_prod",
]

# 业务域（pre 配置内部的 key 前缀，用于 --domain 过滤）
KNOWN_DOMAINS = [
    "video",
    "rag",
    "mainpage",
    "live",
    "live_channel",
    "float_banner",
    "dianping",
]

# ---------------------------------------------------------------------------
# 数据清洗
# ---------------------------------------------------------------------------

def clean_json_str(s: str) -> str:
    """把 DUCC 返回的特殊 JSON 转为标准 JSON"""
    s = s.strip()
    s = s.replace("\\n", "\n")
    s = s.replace("\\:", ":")
    return s


def parse_config_line(line: str) -> tuple:
    """解析一行 key=value，返回值可能是 (key, dict) 或 (key, str)"""
    line = line.strip()
    if not line or "=" not in line:
        return None, None

    key, val = line.split("=", 1)
    val = clean_json_str(val)

    try:
        return key, json.loads(val)
    except (json.JSONDecodeError, Exception):
        return key, val


# ---------------------------------------------------------------------------
# 核心加载逻辑
# ---------------------------------------------------------------------------

def build_url(profile: str) -> str:
    """构建 DUCC 配置拉取 URL"""
    return f"{DUCC_BASE_URL}/{CONFIG_PATH}/{profile}"


def load_config(
    profile: str,
    token: str = DEFAULT_TOKEN,
    long_polling: str = DEFAULT_LONG_POLLING,
    necessary: str = "true",
    timeout: int = 65,
) -> Dict:
    """
    从 DUCC 拉取指定业务域的完整配置。

    Args:
        profile: 业务域名（pre/prod/video/rag/...）
        token: DUCC 鉴权 token
        long_polling: 长轮询超时（毫秒），默认 60000
        necessary: 是否必须响应
        timeout: HTTP 请求超时（秒）

    Returns:
        dict: {config_key: parsed_value}

    Raises:
        requests.RequestException: HTTP 请求失败
    """
    url = build_url(profile)
    headers = {
        "application": "recall-basic-engine",
        "token": token,
        "Accept": "application/properties;charset=UTF-8",
        "If-Modified-Since": "0",
    }
    params = {
        "longPolling": long_polling,
        "necessary": necessary,
    }

    logger.info("拉取 DUCC 配置: profile=%s", profile)
    response = requests.get(url, headers=headers, params=params, timeout=timeout)

    if response.status_code != 200:
        raise requests.RequestException(
            f"DUCC 返回 {response.status_code}: profile={profile}"
        )

    raw = response.text
    configs = {}

    for line in raw.split("\n"):
        key, val = parse_config_line(line)
        if key is not None:
            configs[key] = val

    logger.info("拉取完成: %d 个配置项", len(configs))
    return configs


def load_all_profiles(
    profiles: list = None,
    token: str = DEFAULT_TOKEN,
) -> Dict[str, Dict]:
    """
    批量拉取多个业务域配置。

    Args:
        profiles: 业务域列表，None 则使用 KNOWN_PROFILES
        token: DUCC 鉴权 token

    Returns:
        {profile: {key: value}}
    """
    if profiles is None:
        profiles = KNOWN_PROFILES

    result = {}
    for profile in profiles:
        try:
            result[profile] = load_config(profile, token=token)
        except Exception as e:
            logger.error("拉取 %s 失败: %s", profile, e)
            result[profile] = None
    return result


# ---------------------------------------------------------------------------
# 查询辅助
# ---------------------------------------------------------------------------

def find_configs_by_keyword(configs: Dict, keyword: str) -> Dict:
    """按关键词搜索配置项"""
    return {k: v for k, v in configs.items() if keyword.lower() in k.lower()}


def get_processor_configs(configs: Dict) -> Dict:
    """提取所有处理器（processor）相关的配置项"""
    return {k: v for k, v in configs.items()
            if "processor" in k.lower() or "vertex" in k.lower()}


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------

def main():
    parser = argparse.ArgumentParser(
        description="从 DUCC 拉取 recall-basic-engine 配置",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=f"""
示例:
  python ducc_config_loader.py --profile pre
  python ducc_config_loader.py --profile video -o video_config.json
  python ducc_config_loader.py --list-profiles
  python ducc_config_loader.py --profile pre --search "merge"
  python ducc_config_loader.py --profile pre --processors

已知业务域: {', '.join(KNOWN_PROFILES)}
        """,
    )
    parser.add_argument(
        "--profile", "-p",
        help="业务域名",
    )
    parser.add_argument(
        "--list-profiles", "-l",
        action="store_true",
        help=f"列出所有已知业务域: {', '.join(KNOWN_PROFILES)}",
    )
    parser.add_argument(
        "--output", "-o",
        default=None,
        help="输出 JSON 文件路径（默认输出到 stdout）",
    )
    parser.add_argument(
        "--search", "-s",
        default=None,
        help="按关键词搜索配置项",
    )
    parser.add_argument(
        "--domain", "-d",
        default=None,
        help=f"按业务域过滤: {', '.join(KNOWN_DOMAINS)}",
    )
    parser.add_argument(
        "--processors",
        action="store_true",
        help="只显示 processor 相关配置",
    )
    parser.add_argument(
        "--token",
        default=DEFAULT_TOKEN,
        help=f"DUCC 鉴权 token（默认: {DEFAULT_TOKEN[:8]}...）",
    )
    parser.add_argument(
        "--debug",
        action="store_true",
        help="调试日志",
    )
    args = parser.parse_args()

    logging.basicConfig(
        level=logging.DEBUG if args.debug else logging.INFO,
        format="%(asctime)s [%(levelname)s] %(message)s",
        datefmt="%Y-%m-%d %H:%M:%S",
    )

    # --list-profiles
    if args.list_profiles:
        print(f"已知业务域 ({len(KNOWN_PROFILES)} 个):")
        for p in KNOWN_PROFILES:
            print(f"  {p}")
        return

    # 需要 --profile
    if not args.profile:
        parser.error("需要 --profile 参数")

    # 拉取
    configs = load_config(args.profile, token=args.token)

    # 过滤
    if args.domain:
        configs = find_configs_by_keyword(configs, args.domain)
        logger.info("业务域 '%s': %d 项", args.domain, len(configs))

    if args.processors:
        configs = get_processor_configs(configs)
        logger.info("processor 相关: %d 项", len(configs))

    if args.search:
        configs = find_configs_by_keyword(configs, args.search)
        logger.info("搜索 '%s': %d 项", args.search, len(configs))

    # 输出
    if args.output:
        with open(args.output, "w", encoding="utf-8") as f:
            json.dump(configs, f, indent=2, ensure_ascii=False)
        logger.info("已保存: %s", args.output)
    else:
        print(json.dumps(configs, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    main()
