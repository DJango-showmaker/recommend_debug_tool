package com.jd.gie.content.recall.basic.operator.processor.dianping;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.core.model.util.StrUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.graphengine.core.utils.StringUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

@Slf4j
@Data
public class DPBizProcessProcessor extends FlowProcessor {

    private final static GeoHash geoHash = new GeoHash();

    private Set<String> zxsCities;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        zxsCities = new HashSet<>((List<String>) processorConfig.get("dp_zxs_cities"));
        return null;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        return true;
    }

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        return true;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);
        bizProcess(processContext);
        return emitOutputData(processContext, 0, ProcessContext.class, 1);
    }

    public void bizProcess(ProcessContext processContext) {
        preProcessGeoHash(processContext);
        preProcessArea(processContext);
        preProcessMixPools(processContext);
    }

    private void preProcessMixPools(ProcessContext processContext) {
        String tabPoolParam = "dianping_tab_pools";
        Map<String, Object> tabPools = (Map<String, Object>) RequestUtils
            .getProcessContextValue(processContext, tabPoolParam)
            .orElse(null);
        if (tabPools == null || tabPools.isEmpty()) {
            LogUtil.info("{} param empty", tabPoolParam);
            return;
        }
        String searchTab = (String) RequestUtils.getProcessContextValue(processContext, "tab").orElse(null);
        if (StringUtils.isEmpty(searchTab)) {
            LogUtil.info("tab param empty");
            return;
        }
        String poolId = (String) tabPools.get(searchTab);
        if (StringUtils.isEmpty(poolId)) {
            LogUtil.error("{} pool empty", searchTab);
        }
        processContext.addContextData("dp_biz_pool_id", poolId);
        LogUtil.debug("dp biz request pool_id {}", poolId);
    }

    private void preProcessArea(ProcessContext processContext) {
        Opt16<Object> areaIds = ProcessContextUtil.getValueFromProcessContext(processContext, "areaIds");
        if (areaIds.isPresent()) {
            areaIds.ifPresent(x -> {
                processAreaList(processContext, (List<String>) x);
            });
        }
        else {
            Opt16<Object> area = ProcessContextUtil.getValueFromProcessContext(processContext, "area");
            area.ifPresent(x -> {
                processAreaList(processContext, Arrays.asList(((String) x).split("_")));
            });
        }
    }

    private void processAreaList(ProcessContext processContext, List<String> areaList) {
        if (CollectionUtils.isEmpty(areaList)) {
            return;
        }
        PVLogInfoUtils.log("areaIds", areaList);
        if (areaList.size() == 4) {
            processContext.addContextData("province_id", areaList.get(0));
            if (isMunicipality(areaList.get(0))) {
                processContext.addContextData("province_id", "0");
                processContext.addContextData("city_id", areaList.get(0));
                processContext.addContextData("county_id", areaList.get(1));
                processContext.addContextData("street_id", areaList.get(2));
            }
            else {
                processContext.addContextData("city_id", areaList.get(1));
                processContext.addContextData("county_id", areaList.get(2));
                processContext.addContextData("street_id", areaList.get(3));
            }
        }
    }

    private boolean isMunicipality(String provinceId) {
        if (CollectionUtils.isNotEmpty(zxsCities)) {
            return zxsCities.contains(provinceId);
        }
        return false;
    }

    private void preProcessGeoHash(ProcessContext processContext) {
        // compute geohash
        String latitude = ProcessContextUtil.getValueFromProcessContext(processContext, "latitude")
            .map(Object::toString)
            .orElse("");
        String longitude = ProcessContextUtil.getValueFromProcessContext(processContext, "longitude")
            .map(Object::toString)
            .orElse("");
        if ((!StrUtils.isEmpty(latitude)) && (!StrUtils.isEmpty(longitude))) {
            String geoHash3 = getGeoHash(latitude, longitude, 3);
            String geoHash4 = getGeoHash(latitude, longitude, 4);
            String geoHash5 = getGeoHash(latitude, longitude, 5);
            Opt16.ofNullable(geoHash3).ifPresent(gh -> processContext.addContextData("geohash_3", gh));
            Opt16.ofNullable(geoHash4).ifPresent(gh -> processContext.addContextData("geohash_4", gh));
            Opt16.ofNullable(geoHash5).ifPresent(gh -> processContext.addContextData("geohash_5", gh));
            PVLogInfoUtils.log("geoHash3", geoHash3);
            PVLogInfoUtils.log("geoHash4", geoHash4);
            PVLogInfoUtils.log("geoHash5", geoHash5);
        }

    }

    private String getGeoHash(String latitude, String longitude, int precision) {
        try {
            double lat = NumberUtils.parseNumber(latitude, Double.class);
            double lon = NumberUtils.parseNumber(longitude, Double.class);
            return geoHash.encode(lat, lon, precision);
        }
        catch (Exception e) {
            LogUtil.warn("get geohash failed {}, {}", latitude, longitude, e);
        }
        return null;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

}
