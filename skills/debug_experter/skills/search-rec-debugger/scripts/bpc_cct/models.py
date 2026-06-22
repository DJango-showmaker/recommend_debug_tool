"""
BPC-CCT 配置数据模型

接入层(content_access_service)的配置结构：
  activityId (BPC) → ccts[] → 每个 CCT 对应一个 bizId (merger 场景)

基于 Pydantic v2 实现类型校验和序列化。
"""
from typing import Dict, Optional, List
from pydantic import BaseModel, Field


class ComplementaryConfig(BaseModel):
    """互补配置"""
    complementaryDimension: str = ""
    complementaryRights: str = ""

    model_config = {"extra": "forbid"}


class SjsExpCode(BaseModel):
    """试金石实验配置"""
    sjsDefaultExpCode: str = ""
    sjsExpCode: str = ""
    startTime: str = ""
    endTime: str = ""
    experimentCode: str = ""


class CCTSjsConfig(BaseModel):
    """CCT 试金石实验"""
    productLineCode: str = ""
    touchstoneExpCodes: List[SjsExpCode] = []

    model_config = {"extra": "forbid"}


class CCTConfig(BaseModel):
    """
    CCT（一路召回配置）模型

    每个 CCT 代表一个推荐点位下的一路召回策略，包含以下核心字段：
    - id: CCT 唯一标识
    - bizId: merger 算法层使用的业务场景 ID（排查时关键字段）
    - invokeType: 调用类型 (1=保量, 2=非保量, 3=混排+保量)
    - algorithmType: 算法类型 (JD_VIDEO/JD_LIVE/...)
    - resourceType: 资源类型 (VIDEO_FBL/VIDEO_BL/...)
    - poolId: 内容池 ID 列表
    - filterCodes: 过滤码列表
    """
    id: Optional[str] = None
    isDebug: bool = False
    invokeType: Optional[str] = None
    algorithmType: Optional[str] = None
    algorithmMergerType: Optional[str] = None
    bizId: Optional[str] = None
    channel: Optional[str] = None
    subChannel: Optional[str] = None
    poolId: List[str] = []
    filterCodes: List[str] = []
    type: Optional[str] = None
    mixPoolId: Optional[Dict[str, str]] = None
    resourceType: Optional[str] = None
    recreationJumpNum: Optional[str] = None
    recreationRatio: Optional[str] = None
    hotSource: Optional[str] = None
    planId: Optional[str] = None
    addPageSize: Optional[int] = None
    bizScene: Optional[str] = None
    executionCron: Optional[str] = None
    expoFilter: Optional[bool] = None
    hasLiveThink: Optional[bool] = None
    bizPoolIntervene: Optional[bool] = None
    bizPoolInterveneKey: Optional[str] = None
    videoToLive: Optional[bool] = None
    skuExtension: Optional[bool] = None
    giftFlag: Optional[bool] = None
    preExeFLowId: Optional[str] = None
    addPageNum: Optional[int] = None
    forcePopSku: Optional[bool] = None
    topicFields: Optional[list] = None
    topicDoudiKeys: Optional[list] = None
    fixFormat: bool = False
    dianpingTabPools: Optional[dict] = None
    contentIndex: Optional[int] = None
    mergerFieldsMapping: Optional[dict] = None
    topicStandbyType: Optional[str] = None
    mergerExtendParams: Optional[dict] = None
    enabled: Optional[bool] = None
    transPolicyType: Optional[str] = None
    videoLiveMix: Optional[bool] = None
    needOutputExtFields: Optional[list] = None
    appendToBuryInfo: Optional[dict] = None
    checkByParamKey: Optional[str] = None
    contentTypeSet: Optional[list] = None
    skuBaseInfoFromUads: Optional[str] = None
    sjsConfig: Optional[CCTSjsConfig] = None

    model_config = {"extra": "forbid"}


class BPCConfig(BaseModel):
    """
    BPC（推荐点位）配置模型

    接入层通过 BPC (activityId) 接收客户端请求，
    根据 name/location/pkAbilityCode 等决定行为，
    通过 ccts 列表将请求分发到不同的 merger 场景(bizId)。

    核心字段：
    - name: 点位名称（如"逛-沉浸式单feeds"）
    - location: 坑位配置 "{\"1\":\"6,7,10\",\"2\":\"1,2,5,8,9\"}"
    - pkAbilityCode: PK 能力码
    - ccts: 关联的 CCT 配置列表
    """
    name: Optional[str] = None
    location: Optional[str] = None
    rightPriority: Optional[str] = None
    rightLocation: Optional[str] = None
    shuffle: Optional[str] = None
    scenes: Optional[str] = None
    hybridResult: Optional[str] = None
    enableMultiBizScenes: Optional[str] = None
    complementaryConfig: Optional[ComplementaryConfig] = None
    pkAbilityCode: Optional[str] = None
    defaultPageNum: Optional[int] = None
    enableV2SortAbility: Optional[bool] = None
    hookScene: Optional[str] = None
    ccts: List[CCTConfig] = []

    model_config = {"extra": "forbid"}
