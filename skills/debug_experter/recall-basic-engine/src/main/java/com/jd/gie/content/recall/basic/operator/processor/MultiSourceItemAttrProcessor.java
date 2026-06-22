package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.collection.CollectionUtil;
import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.data.ItemAttrSourceType;
import com.jd.gie.content.recall.basic.model.data.MultiSourceItemAttrConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.CommonJimDBItemAttrInvoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

@Slf4j
@Data
public class MultiSourceItemAttrProcessor extends CommonUADSItemAttrProcessor {

    private MultiSourceItemAttrConfig multiSourceItemAttrConfig;

    private ExecutorService executor;

    @Override
    protected CommonRecallConfig doInitProcessorConfig(Map<String, Object> processorConfig,
            CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        if (processorConfig.containsKey(ConstantsConfig.MULTI_SOURCE_ITEM_ATTR_CONFIG)) {
            multiSourceItemAttrConfig = JSON.parseObject(
                    JSON.toJSONString(processorConfig.get(ConstantsConfig.MULTI_SOURCE_ITEM_ATTR_CONFIG)),
                    MultiSourceItemAttrConfig.class);
            recallConfig.setMultiSourceItemAttrConfig(multiSourceItemAttrConfig);
            setItemAttrConfig(multiSourceItemAttrConfig);
        }
        return recallConfig;
    }

    @Override
    public int doProcess() {
        MaterialItems items = vertex.getAnonymousDependency(0).getTarget().getValue();
        if (items == null || CollectionUtils.isEmpty(items.data())) {
            LogUtil.info("input is empty");
            return 0;
        }
        if (multiSourceItemAttrConfig.getItemAttrSourceType() == ItemAttrSourceType.UADS) {
            fetchItemAttrUADSClient(items.data()
                .stream()
                .map(x -> x.<BasicRecallItem>getFieldValue(brBasicRecallItem))
                .collect(Collectors.toList()));
        }
        else if (multiSourceItemAttrConfig.getItemAttrSourceType() == ItemAttrSourceType.JIMDB) {
            fetchItemAttrJimDBSource(items.data()
                .stream()
                .map(x -> x.<BasicRecallItem>getFieldValue(brBasicRecallItem))
                .collect(Collectors.toList()));
        }
        else {
            throw new RuntimeException(
                    "not support item attr source type " + multiSourceItemAttrConfig.getItemAttrSourceType().name());
        }
        emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
        return 0;
    }

    protected void fetchItemAttrJimDBSource(List<BasicRecallItem> itemList) {
        try {
            List<Future<Integer>> futures = new ArrayList<>();

            if (multiSourceItemAttrConfig.getContentItemFeature() != null
                    && CollectionUtil.isNotEmpty(multiSourceItemAttrConfig.getContentItemFeature().getFeatureList())) {
                addFeatureTaskIfConfigured(futures, multiSourceItemAttrConfig.getContentItemFeature(), itemList,
                        x -> NumberUtils.parseNumber(x.recallItemId(), Long.class), x -> x.recallItemId() != null,
                        CommonJimDBItemAttrInvoker::new);
            }

            if (CollectionUtil.isNotEmpty(multiSourceItemAttrConfig.getSkuFeatureList())) {
                addFeatureTaskIfConfigured(futures, multiSourceItemAttrConfig.getSkuFeatureList(),
                        itemList.stream().filter(x -> x.subItemId() != null).collect(Collectors.toList()),
                        x -> NumberUtils.parseNumber(x.subItemId(), Long.class), x -> true,
                        CommonJimDBItemAttrInvoker::new);
            }

            if (multiSourceItemAttrConfig.getAuthorFeatureList() != null
                    && CollectionUtil.isNotEmpty(multiSourceItemAttrConfig.getAuthorFeatureList().getFeatureList())) {
                addFeatureTaskIfConfigured(futures, multiSourceItemAttrConfig.getAuthorFeatureList(), itemList,
                        x -> NumberUtils.parseNumber(x.recallItemId(), Long.class), x -> x.recallItemId() != null,
                        CommonJimDBItemAttrInvoker::new);

            }
            waitForAllSafely(futures);
        }
        catch (Exception e) {
            LogUtil.error("fetch item attr uads client error", e);
        }
    }

}
