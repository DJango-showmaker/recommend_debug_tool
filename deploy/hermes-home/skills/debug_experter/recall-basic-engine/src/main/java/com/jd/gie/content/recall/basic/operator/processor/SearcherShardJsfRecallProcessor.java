package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.operators.JsfConfig;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.domain.util.RoundRobinUtil;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.gie.framework.infrastructure.third.SearcherAsyncShardInvoker;
import com.jd.gie.framework.infrastructure.third.SearcherShardInvoker;
import com.jd.gie.framework.infrastructure.third.SearcherShardInvokerV3;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.jd.gie.framework.common.config.consts.ConstantsFrame.JSF_SOURCE;

/**
 * Created On 2024-06-20
 *
 * @author ph
 * @date 2024/6/20 21:02
 * @since 1.0.0
 */
@Log4j2
@Getter
public class SearcherShardJsfRecallProcessor extends FlowProcessor {

    // (name = P_C_MATCH_KEY, desc = "processor的匹配key")
    protected List<String> matchKey;

    // (name = "recallCount", nameCn = "召回数量", desc = "召回数量")
    protected Integer recallCount;

    // (name = "extParams", nameCn = "个性化入参", desc = "召回请求中个性化的入参数据")
    protected List<String> extParams;

    // (name = "materialType", nameCn = "素材类型", desc = "娱乐还是非娱乐类型")
    protected Map<String, String> materialType;

    // (name = "deliverMode", required = true, nameCn = "分发类型", desc =
    // "分发类型,返回数据的deliverMode优先级高")
    protected Integer deliverMode;

    // (name = "userTowerAlias", nameCn = "用户塔向量数据别名", desc = "用户塔向量数据别名,在userInfo中的列")
    protected String userTowerAlias;

    // (name = RECALL_ID, required = true, nameCn = "search服务的召回ID", desc =
    // "search服务的召回ID(search的图ID)")
    private String recallId;

    // (name = "timeout", required = true, nameCn = "超时时间", desc = "超时时间")
    private long timeout;

    // (name = JSF_SOURCE, required = true, nameCn = "search服务源", desc = "search服务源")
    private String jsfSource;

    // (name = "listenType", nameCn = "ducc监听或者zk监听", desc = "ducc监听或者zk监听")
    private String listenType;

    // (name = "lbType", nameCn = "负载均衡方式", desc = "random或者polling")
    private String lbType;

    // (name = "sType", nameCn = "searcher请求方式", desc = "")
    private Integer sType;

    // (name = "nprobe", nameCn = "打散截断长度", desc = "打散截断长度")
    private Integer nprobe;

    // (name = "topK", nameCn = "打散截断长度", desc = "打散截断长度")
    private Integer topK;

    // (name = "threshold", nameCn = "threshold阈值", desc = "threshold阈值")
    private Integer threshold;

    // (name = "async", nameCn = "是否异步", desc = "是否异步")
    private boolean async;

    // (name = "itemWithAttr", nameCn = "searcher召回是否带item的属性", desc =
    // "默认是不带的,如果带的话,需要设置为true")
    private boolean itemWithAttr;

    // (name = "isOnlineCid3", nameCn = "searcher召回采用离线or在线的cid3", desc =
    // "默认是离线（兼容线上的）,如果在线设为true")
    private boolean isOnlineCid3;

    // (name = "shardNum", nameCn = "请求的分片数量", desc = "请求的分片数量,用于降级.为空的话,不选择.")
    private Integer shardNum;

    // (name = "zkPath", nameCn = "zk的监听路径", desc = "zk的监听路径")
    private String zkPath;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getNamedEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    protected ProcessorType getProcessorType() {
        return ProcessorType.RECALL;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        recallId = (String) processorConfig.get("recallId");
        shardNum = (Integer) processorConfig.get("shardNum");
        jsfSource = (String) processorConfig.get(JSF_SOURCE);

        sType = (Integer) processorConfig.get("sType");
        timeout = (Long) processorConfig.getOrDefault("timeout", 180L);
        setNodeTimeOut(timeout);
        recallCount = (Integer) processorConfig.getOrDefault("recallCount", 2000);
        listenType = (String) processorConfig.getOrDefault("listenType", "ducc");
        deliverMode = (Integer) processorConfig.get("deliverMode");
        lbType = (String) processorConfig.getOrDefault("lbType", "roundRobin");
        if (processorConfig.containsKey("materialType")) {
            materialType = (Map<String, String>) processorConfig.get("materialType");
        }
        nprobe = Integer.parseInt((String) processorConfig.getOrDefault("nprobe", "64"));
        topK = Integer.parseInt((String) processorConfig.getOrDefault("topK", "250"));
        threshold = Integer.parseInt((String) processorConfig.getOrDefault("threshold", "1000"));
        async = (Boolean) processorConfig.getOrDefault("async", true);
        itemWithAttr = (Boolean) processorConfig.getOrDefault("itemWithAttr", false);
        isOnlineCid3 = (Boolean) processorConfig.getOrDefault("isOnlineCid3", false);
        zkPath = (String) processorConfig.getOrDefault("zkPath", "");
        return processorConfig;
    }

    @Override
    protected int doProcess() {
        try {
            ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);

            Map<String, String> roundRobinData = getRoundRobinData();

            Map<String, Object> matchMap = SearcherJsfRecallProcessor.processMatchKey(processContext, this.matchKey);
            Map<String, List<String>> partInfo = roundRobinData.entrySet()
                .stream()
                .collect(Collectors.groupingBy(e -> String.valueOf(e.getValue()),
                        Collectors.mapping(Map.Entry::getKey, Collectors.toList())));

            DataSet<Row> dataSet = querySearcher(partInfo, processContext, matchMap);

            MaterialItems items = new MaterialItems(
                    dataSet.getData().stream().map(SimpleDoc::convertFromRow).collect(Collectors.toList()));
            return emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
        }
        catch (Exception e) {
            LogUtil.error("SearcherShardJsfRecallProcessor error", e);
        }
        return -1;
    }

    private Map<String, String> getRoundRobinData() {
        Map<String, String> roundRobinData;
        if ("zk".equals(listenType)) {
            roundRobinData = "random".equals(lbType) ? RoundRobinUtil.getInstance().selectRandomRoundRobinData(shardNum)
                    : RoundRobinUtil.getInstance().selectZkRoundRobinData(zkPath);
        }
        else {
            roundRobinData = "random".equals(lbType) ? RoundRobinUtil.getInstance().selectRandomRoundRobinData(shardNum)
                    : RoundRobinUtil.getInstance().selectRoundRobinData();
        }
        return roundRobinData;
    }

    private DataSet<Row> querySearcher(Map<String, List<String>> partInfo, ProcessContext processContext,
            Map<String, Object> matchMap) {
        DataSet<Row> dataSet = null;
        Opt16<JsfConfig> jsfConfig = JsonUtils.getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(),
                jsfSource, JsfConfig.class);
        boolean async = jsfConfig.map(JsfConfig::isAsync).orElse(false);
        if (sType == 5) {
            dataSet = new SearcherShardInvokerV3(jsfSource).setRecallId(recallId)
                .setDeliverMode(deliverMode)
                .setPartInfo(partInfo)
                .setPtypeMappingMType(materialType)
                .setTimeout(timeout)
                .setUserTowerAlias(userTowerAlias)
                .setParams(SearcherJsfRecallProcessor.getParams(null, processContext, matchMap, recallCount, null,
                        extParams))
                .doInvoke()
                .orElseGet(DataSet::new);
        }
        else {
            if (async) {
                // 优化过的版本测试
                dataSet = new SearcherAsyncShardInvoker(jsfSource).setRecallId(recallId)
                    .setDeliverMode(deliverMode)
                    .setPartInfo(partInfo)
                    .setPtypeMappingMType(materialType)
                    .setTimeout(timeout)
                    .setUserTowerAlias(userTowerAlias)
                    .setParams(SearcherJsfRecallProcessor.getParams(null, processContext, matchMap, recallCount, null,
                            extParams))
                    .setBizId(processContext.getBizId())
                    .doInvoke()
                    .orElseGet(DataSet::new);
            }
            else {
                dataSet = new SearcherShardInvoker(jsfSource).setRecallId(recallId)
                    .setDeliverMode(deliverMode)
                    .setPartInfo(partInfo)
                    .setPtypeMappingMType(materialType)
                    .setTimeout(timeout)
                    .setUserTowerAlias(userTowerAlias)
                    .setParams(SearcherJsfRecallProcessor.getParams(null, processContext, matchMap, recallCount, null,
                            extParams))
                    .setBizId(processContext.getBizId())
                    .doInvoke()
                    .orElseGet(DataSet::new);
            }
        }

        // if (isEnableOptSearcher) {
        // dataSet = new SearcherShardInvokerV2(jsfSource).setRecallId(recallId)
        // .setDeliverMode(deliverMode)
        // .setPartInfo(partInfo)
        // .setPtypeMappingMType(materialType)
        // .setTimeout(timeout)
        // .setUserTowerAlias(userTowerAlias)
        // .setParams(SearcherJsfRecallProcessor.getParams(null, processContext, matchMap,
        // recallCount, null,
        // extParams))
        // .setBizId(processContext.getBizId())
        // .doInvoke()
        // .orElseGet(DataSet::new);
        // }
        // else
        // if (sType == 4) {
        // // dataSet = new
        // Row mainSeedRow = new Row();
        // Row userInfo = new Row();
        // dataSet = new SearcherShardInvokerV3(jsfSource).setRecallId(recallId)
        // .setDeliverMode(deliverMode)
        // .setPartInfo(partInfo)
        // .setPtypeMappingMType(materialType)
        // .setTimeout(timeout)
        // .setUserTowerAlias(userTowerAlias)
        // .setRecallCount(recallCount)
        // .setTopK(topK)
        // .setNprobe(nprobe)
        // .setRequest(processContext.getRequest())
        // .setBizId(processContext.getBizId())
        // .setMainSeedRow(mainSeedRow)
        // .setItemWithAttr(itemWithAttr)
        // .setOnlineCid3(isOnlineCid3)
        // .setUserInfo(userInfo)
        // .setBizId(processContext.getBizId())
        // .setAsync(async)
        // .setSType(sType)
        // .setThreshold(threshold)
        // .doInvoke()
        // .orElseGet(DataSet::new);
        // }
        // else if (sType == 5) {
        // dataSet = new SearcherShardInvokerV3(jsfSource).setRecallId(recallId)
        // .setDeliverMode(deliverMode)
        // .setPartInfo(partInfo)
        // .setPtypeMappingMType(materialType)
        // .setTimeout(timeout)
        // .setUserTowerAlias(userTowerAlias)
        // .setParams(SearcherJsfRecallProcessor.getParams(null, processContext, matchMap,
        // recallCount, null,
        // extParams))
        // .doInvoke()
        // .orElseGet(DataSet::new);
        // }
        // else {
        //
        // }
        return dataSet;
    }

}
