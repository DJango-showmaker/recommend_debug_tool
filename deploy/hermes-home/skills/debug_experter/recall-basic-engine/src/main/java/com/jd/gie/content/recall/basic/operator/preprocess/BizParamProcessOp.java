package com.jd.gie.content.recall.basic.operator.preprocess;

import com.jd.gie.content.recall.basic.operator.utils.GeoHash;
import com.jd.gie.core.model.common.v2.annotation.ConfigInit;
import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.core.model.util.StrUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.gie.framework.infrastructure.domain.AbstractBaseProcessor;
import com.jd.ninen.graphengine.common.v2.ProcessorConfig;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.util.MD5Util;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;

@Slf4j
public class BizParamProcessOp extends AbstractBaseProcessor {

    private final GeoHash geoHash = new GeoHash();

    @ConfigInit(name = "zxs", nameCn = "直辖市集合", desc = "直辖市集合")
    private List<String> zxcSet;

    @Override
    public void doInit(ProcessorConfig processorConfig) {
    }

    @Override
    public DataSet<Row> doExecute(ProcessContext processContext, Map<String, DataSet<Row>> map) {
        preProcessGeoHash(processContext);
        preProcessArea(processContext);
        preProcessPin(processContext);

        return DataSet.EMPTY_DS;
    }

    private void preProcessPin(ProcessContext processContext) {
        ProcessContextUtil.getValueFromProcessContext(processContext, "pin").ifPresent(x -> {
            String md5Pin = MD5Util.toMD5((String) x, 32);
            processContext.addContextData("md5Pin", md5Pin);
        });
    }

    private void preProcessArea(ProcessContext processContext) {
        ProcessContextUtil.getValueFromProcessContext(processContext, "area").ifPresent(x -> {
            String[] areaList = (String.valueOf(x)).split("_");
            if (areaList.length == 4) {
                processContext.addContextData("province_id", areaList[0]);
                if (isMunicipality(areaList[0])) {
                    processContext.addContextData("city_id", areaList[0]);
                    processContext.addContextData("county_id", areaList[1]);
                    processContext.addContextData("street_id", areaList[2]);
                }
                else {
                    processContext.addContextData("city_id", areaList[1]);
                    processContext.addContextData("county_id", areaList[2]);
                    processContext.addContextData("street_id", areaList[3]);
                }
            }
        });
    }

    private boolean isMunicipality(String provinceId) {
        if (CollectionUtils.isNotEmpty(zxcSet)) {
            return zxcSet.contains(provinceId);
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
        }

    }

    private String getGeoHash(String latitude, String longitude, int precision) {
        try {
            double lat = NumberUtils.parseNumber(latitude, Double.class);
            double lon = NumberUtils.parseNumber(longitude, Double.class);
            return geoHash.encode(lat, lon, precision);
        }
        catch (Exception e) {
            log.warn("get geohash failed {}, {}", latitude, longitude, e);
        }
        return null;
    }

}
