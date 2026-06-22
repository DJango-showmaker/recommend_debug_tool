"""
BPC-CCT 配置生成工具配置

将 notebook 中的硬编码配置集中管理，方便不同环境切换。
"""
import os
from dataclasses import dataclass, field
from typing import Dict, List


@dataclass
class RedisConfig:
    """Redis 连接配置"""
    host: str = "ap2.jd.local"
    port: int = 5360
    db: int = 0
    # 线上 jimdb - 用于 BPC/CCT 配置查询
    password: str = "jim://2707311565994360115/25864"
    # 版本查询专用
    version_password: str = "jim://2770365254057860665/23505"


@dataclass
class MySQLConfig:
    """MySQL (JED) 连接配置"""
    host: str = "gate125a.jed.jddb.com"
    port: int = 3358
    database: str = "cfc"
    user: str = "cfc_rr"
    password: str = "gbNzmMHsFdXDA1KY"


@dataclass
class AppConfig:
    """应用配置"""
    redis: RedisConfig = field(default_factory=RedisConfig)
    mysql: MySQLConfig = field(default_factory=MySQLConfig)


# merger 服务器与 bizId 的映射关系
# 用于判断一个 bizId 归属于哪个 merger 服务集群
MERGER_SERVER_BIZID: Dict[str, List[str]] = {
    "topic-recommend": [
        "10000090", "10000071", "10000080", "10000070", "10000063",
        "10000062", "10000061", "10000060", "10000059", "10000058",
        "10000057", "10000056", "10000055", "10000054", "10000053",
        "10000052", "10000051", "10000050", "10000108", "10000107",
        "10000106", "10000105", "10000104", "10000103", "10000102",
        "10000101", "10000100",
    ],
    "ai-merge-engine-video": [
        "10000088", "10000087", "10000086", "20000020", "10000044",
        "10000043", "10000042", "10000041", "10000040", "10000010",
        "40000008", "40000001",
    ],
    "live-channel-algo": [
        "21000009", "20000024", "21000008", "21000007", "21000006",
        "40001003", "40001002", "21000004", "20000022", "20000007",
        "20000004", "20000001",
    ],
    "ai-merger-engine-live": [
        "40001004", "40001001", "40001000", "40000007", "40000006",
        "40000002",
    ],
}

# 默认可从环境变量覆盖敏感配置
def get_config() -> AppConfig:
    """获取配置，支持环境变量覆盖"""
    config = AppConfig()

    # 环境变量覆盖
    if os.environ.get("REDIS_HOST"):
        config.redis.host = os.environ["REDIS_HOST"]
    if os.environ.get("REDIS_PORT"):
        config.redis.port = int(os.environ["REDIS_PORT"])
    if os.environ.get("REDIS_PASSWORD"):
        config.redis.password = os.environ["REDIS_PASSWORD"]
    if os.environ.get("REDIS_VERSION_PASSWORD"):
        config.redis.version_password = os.environ["REDIS_VERSION_PASSWORD"]
    if os.environ.get("MYSQL_HOST"):
        config.mysql.host = os.environ["MYSQL_HOST"]
    if os.environ.get("MYSQL_PORT"):
        config.mysql.port = int(os.environ["MYSQL_PORT"])
    if os.environ.get("MYSQL_USER"):
        config.mysql.user = os.environ["MYSQL_USER"]
    if os.environ.get("MYSQL_PASSWORD"):
        config.mysql.password = os.environ["MYSQL_PASSWORD"]
    if os.environ.get("MYSQL_DATABASE"):
        config.mysql.database = os.environ["MYSQL_DATABASE"]

    return config
