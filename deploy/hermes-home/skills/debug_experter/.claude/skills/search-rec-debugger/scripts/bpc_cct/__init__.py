"""
bpc_cct - 接入层 BPC-CCT 配置工具

从 Redis + MySQL 拉取接入层所有推荐点位(BPC)及关联的召回配置(CCT)，
生成完整的 bpc_cct_config 配置文件。

模块:
  - config: 配置管理（Redis/MySQL 连接信息）
  - models: Pydantic 数据模型（BPCConfig, CCTConfig 等）
  - fetcher: 数据拉取函数（Redis/MySQL 查询）
  - generate_config: 主生成脚本
  - process_traffic: 后处理工具（合并流量数据）
  - export_csv: CSV 导出工具
"""
