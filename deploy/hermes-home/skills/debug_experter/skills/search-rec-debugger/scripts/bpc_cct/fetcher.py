"""
配置拉取模块

从 Redis 和 MySQL 获取 BPC/CCT 配置数据。

数据源：
  - Redis (jimdb): BPC 配置、CCT 配置、AB 实验配置、版本号
  - MySQL (JED): ky_bp_config_info 等关联表
"""
import json
import logging
from typing import Optional, Tuple
from dataclasses import dataclass

import redis
import mysql.connector
from mysql.connector import Error as MySQLError

try:
    from .config import AppConfig, get_config
    from .models import CCTSjsConfig, CCTConfig, BPCConfig
except ImportError:
    from config import AppConfig, get_config
    from models import CCTSjsConfig, CCTConfig, BPCConfig

logger = logging.getLogger(__name__)


# ---------------------------------------------------------------------------
# Redis 连接
# ---------------------------------------------------------------------------

def create_redis_client(cfg: Optional[AppConfig] = None) -> redis.Redis:
    """创建 Redis 连接（用于 BPC/CCT 配置查询）"""
    if cfg is None:
        cfg = get_config()
    return redis.Redis(
        host=cfg.redis.host,
        port=cfg.redis.port,
        db=cfg.redis.db,
        password=cfg.redis.password,
    )


def create_version_redis_client(cfg: Optional[AppConfig] = None) -> redis.Redis:
    """创建 Redis 连接（用于版本查询）"""
    if cfg is None:
        cfg = get_config()
    return redis.Redis(
        host=cfg.redis.host,
        port=cfg.redis.port,
        db=cfg.redis.db,
        password=cfg.redis.version_password,
    )


# ---------------------------------------------------------------------------
# Redis 数据查询
# ---------------------------------------------------------------------------

def get_bp_ab_config(
    bpcode: str, jimdb: redis.Redis
) -> Optional[Tuple[str, str, bool]]:
    """
    根据业务线编码获取 AB 测试配置信息

    从 Redis 中查询指定业务线(bpcode)的 AB 测试配置，
    解析并提取冷启动实验的配置参数。

    Args:
        bpcode: 业务线编码（如 BPC-xxx）
        jimdb: Redis 连接对象

    Returns:
        成功时返回 (bpcode, sjs实验码, 是否冷启动模型层)
        无配置或解析失败时返回 None
    """
    key = f"BP_SJS_PREFIX#{bpcode}"
    resp = jimdb.get(key)
    if resp is None:
        return None

    try:
        obj = json.loads(resp)
        for exp in obj.get("touchstoneExpCodes", []):
            model_layer = exp.get("modelLayer", "") == "coldStart"
            sjs_exp_code = exp.get("sjsExpCode", "")
            return bpcode, sjs_exp_code, model_layer
    except Exception:
        logger.warning("Failed to parse BP AB config, raw: %s", resp)
        raise
    return None


def get_bp_version(bpc: str, version_redis: redis.Redis) -> Optional[int]:
    """
    获取 BPC 当前版本号

    Args:
        bpc: BPC 编码
        version_redis: 版本号专用 Redis 连接

    Returns:
        版本号（int），无配置时返回 None
    """
    key = f"MULTI_RIGHTS_VERSION#{bpc}"
    resp = version_redis.get(key)
    if resp is None:
        logger.debug("get_bp_version is none, key: %s", key)
        return None
    return int(resp)


def get_cct_ab_config(cct: str, jimdb: redis.Redis) -> Optional[CCTSjsConfig]:
    """
    获取 CCT 对应的试金石实验配置

    Args:
        cct: CCT 编码
        jimdb: Redis 连接对象

    Returns:
        CCTSjsConfig 对象，无配置时返回 None
    """
    key = f"ACT_ORTHOGONAL_EXP_PREFIX#{cct}"
    resp = jimdb.get(key)
    if resp is None:
        return None
    try:
        return CCTSjsConfig.model_validate_json(resp)
    except Exception:
        logger.warning("Failed to parse CCT AB config for key: %s", key)
        raise


def get_cct_config(cct: str, jimdb: redis.Redis) -> Optional[CCTConfig]:
    """
    获取 CCT 完整配置

    Args:
        cct: CCT 编码（如 CCT-2023-0810-0001）
        jimdb: Redis 连接对象

    Returns:
        CCTConfig 对象，无配置时返回 None
    """
    cct = cct.strip()
    if cct == "":
        return None
    key = f"ACT_DETAIL_PREFIX#{cct}"
    resp = jimdb.get(key)
    if resp is None:
        logger.debug("get_cct_config is none, key: %s", key)
        return None
    try:
        return CCTConfig.model_validate_json(resp)
    except Exception:
        logger.warning("Failed to parse CCT config, key: %s, raw: %s", key, resp)
        raise


def get_bpc_config(
    bpc: str, jimdb: redis.Redis, version: int
) -> Optional[BPCConfig]:
    """
    获取 BPC 完整配置

    Args:
        bpc: BPC 编码
        jimdb: Redis 连接对象
        version: BPC 版本号

    Returns:
        BPCConfig 对象，无配置时返回 None
    """
    key = f"BP_CONFIG#{bpc}#{version}"
    resp = jimdb.get(key)
    if resp is None:
        logger.debug("get_bpc_config is none, key: %s", key)
        return None
    try:
        return BPCConfig.model_validate_json(resp)
    except Exception:
        logger.warning("Failed to parse BPC config, key: %s, raw: %s", key, resp)
        raise


# ---------------------------------------------------------------------------
# MySQL 连接
# ---------------------------------------------------------------------------

def jed_connect(cfg: Optional[AppConfig] = None):
    """
    建立 JED (MySQL) 数据库连接

    Args:
        cfg: 应用配置，None 则使用默认配置

    Returns:
        mysql.connector 连接对象，失败返回 None
    """
    if cfg is None:
        cfg = get_config()

    try:
        connection = mysql.connector.connect(
            host=cfg.mysql.host,
            port=cfg.mysql.port,
            database=cfg.mysql.database,
            user=cfg.mysql.user,
            password=cfg.mysql.password,
        )
        if connection.is_connected():
            logger.info("Successfully connected to JED database")
            return connection
    except MySQLError as e:
        logger.error("Failed to connect to JED: %s", e)
    return None


# ---------------------------------------------------------------------------
# MySQL 数据查询
# ---------------------------------------------------------------------------

@dataclass
class BPCMappingData:
    """从 MySQL 查询到的 BPC 关联数据"""
    ability_map: dict   # bp_config_identification → ability_code
    bpc_name_map: dict  # bp_code → cluster_name


def query_bpc_mappings(connection) -> BPCMappingData:
    """
    查询 MySQL 中的 BPC 关联表

    查询 ky_bp_rights_ability_mapping（能力调用类型映射）
    和 ky_bp_cluster_info（BPC 集群名映射）

    Args:
        connection: MySQL 连接对象

    Returns:
        BPCMappingData 包含两个映射字典
    """
    cursor = connection.cursor()

    # 1. 能力调用类型映射
    # ky_bp_rights_ability_mapping 字段:
    #   id, bp_config_identification, ability_code, ability_order
    cursor.execute("select * from ky_bp_rights_ability_mapping")
    ability_map = {}
    for row in cursor.fetchall():
        bp_config_identification = row[1]  # 如 "BPC-xxx#SORT_LOCAL_CALL#1"
        ability_code = row[2]               # 如 "sort_local_call_rights"
        ability_map[bp_config_identification] = ability_code

    # 2. BPC 集群名映射
    # ky_bp_cluster_info 字段:
    #   id, cluster_code, cluster_name, bp_code, input_pattern, app_key, peak_value
    cursor.execute("select * from ky_bp_cluster_info")
    bpc_name_map = {}
    for row in cursor.fetchall():
        cluster_name = row[2]
        bp_code = row[3]
        bpc_name_map[bp_code] = cluster_name

    cursor.close()
    return BPCMappingData(ability_map=ability_map, bpc_name_map=bpc_name_map)


def query_bpc_config_rows(connection):
    """
    查询 ky_bp_config_info 表的所有行

    返回字段：
      id, bp_code, ..., pk_type, cct, version, bp_config_identification, ...

    Returns:
        list of tuples
    """
    cursor = connection.cursor()
    cursor.execute("select * from ky_bp_config_info")
    rows = cursor.fetchall()
    cursor.close()
    return rows
