#!/usr/bin/env python3
"""
生成 BPC-CCT 配置文件

从 Redis + MySQL 拉取接入层所有 BPC 点位及关联的 CCT 配置，
输出为 JSON 文件（即 bpc_cct_config）。

使用方式：
    # 使用默认配置生成
    python -m scripts.bpc_cct.generate_config

    # 指定输出路径
    python -m scripts.bpc_cct.generate_config -o /path/to/output.json

    # 调试模式（更多日志）
    python -m scripts.bpc_cct.generate_config --debug

依赖：
    pip install redis pydantic mysql-connector-python
"""
import json
import argparse
import logging
import sys
from pathlib import Path
from typing import Dict

try:
    from .config import get_config
    from .fetcher import (
        create_redis_client,
        create_version_redis_client,
        jed_connect,
        get_bp_version,
        get_bpc_config,
        get_cct_config,
        get_cct_ab_config,
        query_bpc_mappings,
        query_bpc_config_rows,
    )
except ImportError:
    from config import get_config
    from fetcher import (
        create_redis_client,
        create_version_redis_client,
        jed_connect,
        get_bp_version,
        get_bpc_config,
        get_cct_config,
        get_cct_ab_config,
        query_bpc_mappings,
        query_bpc_config_rows,
    )

logger = logging.getLogger(__name__)


def generate_config(output_path: str = None) -> Dict:
    """
    生成 BPC-CCT 完整配置

    流程：
      1. 连接 Redis 和 MySQL
      2. 从 MySQL 查询 BPC 关联表（能力映射、集群名）
      3. 从 MySQL 查询 ky_bp_config_info（BPC-CCT 关联）
      4. 遍历每条记录：
         a. 获取 BPC 版本号（Redis）
         b. 获取 BPC 配置（Redis）
         c. 获取 CCT 配置（Redis）
         d. 组装 BPC.ccts
      5. 输出 JSON 文件

    Args:
        output_path: 输出文件路径，None 则返回 dict

    Returns:
        bpc_map: {bpc_code: bpc_config_dict}
    """
    logger.info("=== 开始生成 BPC-CCT 配置 ===")

    # 1. 连接数据源
    cfg = get_config()
    logger.info("连接 Redis: %s:%s", cfg.redis.host, cfg.redis.port)
    r = create_redis_client(cfg)
    version_redis = create_version_redis_client(cfg)

    logger.info("连接 MySQL: %s:%s/%s", cfg.mysql.host, cfg.mysql.port, cfg.mysql.database)
    connection = jed_connect(cfg)
    if connection is None:
        logger.error("MySQL 连接失败，退出")
        sys.exit(1)

    try:
        # 2. 查询关联表
        mappings = query_bpc_mappings(connection)
        logger.info("能力映射: %d 条, 集群名: %d 条",
                     len(mappings.ability_map), len(mappings.bpc_name_map))

        # 3. 查询 BPC 配置行
        rows = query_bpc_config_rows(connection)
        logger.info("ky_bp_config_info: %d 条记录", len(rows))

        # 4. 主循环：逐条处理
        bpc_map: Dict = {}
        bpc_map_json: Dict = {}
        bpc_version_map: Dict[str, int] = {}

        for row in rows:
            bpc = row[1]          # bp_code
            pk_type = row[3]      # pk_type
            cct = row[4]          # cct code
            version = row[5]      # version
            bp_config_identification = row[6]  # bp_config_identification

            bpc_name = mappings.bpc_name_map.get(bpc, "")

            # 4a. 获取 BPC 版本号（缓存）
            bpc_version = None
            if bpc in bpc_version_map:
                bpc_version = bpc_version_map[bpc]
            else:
                bpc_version = get_bp_version(bpc, version_redis)
                if bpc_version is not None:
                    bpc_version_map[bpc] = bpc_version

            # 4b. 版本不匹配则跳过
            if bpc_version is None or version != bpc_version:
                continue

            # 4c. 获取/初始化 BPC 配置
            bpc_value = bpc_map.get(bpc)
            if bpc_value is None:
                bpc_value = get_bpc_config(bpc, r, version)
                if bpc_value is None:
                    logger.debug("跳过 BPC（无配置）: %s", bpc)
                    continue
                bpc_value.name = bpc_name
                bpc_map[bpc] = bpc_value

            # 4d. 设置 PK 能力码
            if pk_type != "" and bp_config_identification in mappings.ability_map:
                bpc_value.pkAbilityCode = mappings.ability_map[bp_config_identification]

            # 4e. 获取 CCT 配置
            cct_value = get_cct_config(cct, r)
            cct_ab_config = get_cct_ab_config(cct, r)

            if cct_value is not None:
                cct_value.sjsConfig = cct_ab_config
                if bpc_value.ccts is None:
                    bpc_value.ccts = []
                cct_value.id = cct
                bpc_value.ccts.append(cct_value)

        # 5. 序列化
        for k, v in bpc_map.items():
            bpc_map_json[k] = json.loads(v.model_dump_json())

        logger.info("生成完成: %d 个 BPC", len(bpc_map_json))

        # 6. 输出
        if output_path:
            output_path = Path(output_path)
            output_path.parent.mkdir(parents=True, exist_ok=True)
            with open(output_path, "w", encoding="utf-8") as f:
                json.dump(bpc_map_json, f, indent=4, ensure_ascii=False)
            logger.info("已写入: %s", output_path)

        return bpc_map_json

    finally:
        connection.close()
        logger.info("MySQL 连接已关闭")


def main():
    parser = argparse.ArgumentParser(
        description="生成 BPC-CCT 配置文件",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="""
示例:
  python -m scripts.bpc_cct.generate_config -o ../bpc_cct_config
  python -m scripts.bpc_cct.generate_config --debug
        """,
    )
    parser.add_argument(
        "-o", "--output",
        default=None,
        help="输出文件路径（默认打印到 stdout）",
    )
    parser.add_argument(
        "--debug",
        action="store_true",
        help="开启调试日志",
    )
    args = parser.parse_args()

    # 日志配置
    logging.basicConfig(
        level=logging.DEBUG if args.debug else logging.INFO,
        format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
        datefmt="%Y-%m-%d %H:%M:%S",
    )

    result = generate_config(output_path=args.output)

    if args.output is None:
        # 输出到 stdout
        print(json.dumps(result, indent=4, ensure_ascii=False))


if __name__ == "__main__":
    main()
