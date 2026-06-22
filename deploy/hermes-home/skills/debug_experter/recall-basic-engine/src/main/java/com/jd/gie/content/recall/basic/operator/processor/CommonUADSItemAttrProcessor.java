package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.collection.CollectionUtil;
import com.google.common.collect.Maps;
import com.jd.fastjson.JSON;
import com.jd.framework.thread.core.spring.DongThreadPoolTaskExecutorBean;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.data.CommonUADSItemAttrConfig;
import com.jd.gie.content.recall.basic.model.data.ItemFeatureListConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.CommonUADSItemAttrInvoker;
import com.jd.gie.content.recall.basic.operator.third.CommonUADSItemAttrV2Invoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.util.ThreadUtils;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.tomcat.util.bcel.Const;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

@Slf4j
@Data
public class CommonUADSItemAttrProcessor extends TriggerFetchProcessor {

    protected static final ExecutorService TASK_EXECUTOR = ThreadUtils.ioExecutorService(8, 160,
            new ArrayBlockingQueue<>(500), "itemAttrTaskExecutor");

    private CommonUADSItemAttrConfig itemAttrConfig;

    private ExecutorService executor;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(MaterialItems.class);
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    protected CommonRecallConfig doInitProcessorConfig(Map<String, Object> processorConfig,
            CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        if (processorConfig.containsKey(ConstantsConfig.UADS_ITEM_ATTR_CONFIG)) {
            itemAttrConfig = JSON.parseObject(
                    JSON.toJSONString(processorConfig.get(ConstantsConfig.UADS_ITEM_ATTR_CONFIG)),
                    CommonUADSItemAttrConfig.class);
            recallConfig.setUadsItemAttrConfig(itemAttrConfig);
        }
        initTaskThreadPool();
        return recallConfig;
    }

    protected void initTaskThreadPool() {
        try {
            DongThreadPoolTaskExecutorBean executorService = SpringUtils.getBean("itemAttrTaskExecutor");
            if (executorService != null) {
                executor = executorService.getThreadPoolExecutor();
            }
            else {
                executor = TASK_EXECUTOR;
            }
        }
        catch (Exception e) {
            LogUtil.error("build fetch task thread pool failed, use default", e);
            executor = TASK_EXECUTOR;
        }
    }

    @Override
    public int doProcess() {
        MaterialItems items = vertex.getAnonymousDependency(0).getTarget().getValue();
        if (items == null || CollectionUtils.isEmpty(items.data())) {
            LogUtil.info("input is empty");
            return 0;
        }
        if (itemAttrConfig.isUseUADSClient()) {
            fetchItemAttrUADSClient(items.data()
                .stream()
                .map(x -> x.<BasicRecallItem>getFieldValue(brBasicRecallItem))
                .collect(Collectors.toList()));
        }
        else {
            fetchItemAttrItemService(items.data()
                .stream()
                .map(x -> x.<BasicRecallItem>getFieldValue(brBasicRecallItem))
                .collect(Collectors.toList()));
        }
        emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
        return 0;
    }

    private void fetchItemAttrItemService(List<BasicRecallItem> itemList) {
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            if (itemAttrConfig.getContentItemFeature() != null
                    && CollectionUtil.isNotEmpty(itemAttrConfig.getContentItemFeature().getFeatureList())) {
                addFeatureTaskIfConfigured(futures, itemAttrConfig.getContentItemFeature(), itemList,
                        x -> NumberUtils.parseNumber(x.recallItemId(), Long.class), x -> x.recallItemId() != null,
                        CommonUADSItemAttrInvoker::new);
            }

            if (CollectionUtil.isNotEmpty(itemAttrConfig.getSkuFeatureList())) {
                addFeatureTaskIfConfigured(futures, itemAttrConfig.getSkuFeatureList(), itemList,
                        x -> NumberUtils.parseNumber(x.subItemId(), Long.class), x -> x.subItemId() != null,
                        CommonUADSItemAttrInvoker::new);
            }

            if (itemAttrConfig.getAuthorFeatureList() != null
                    && CollectionUtil.isNotEmpty(itemAttrConfig.getAuthorFeatureList().getFeatureList())) {
                addFeatureTaskIfConfigured(futures, itemAttrConfig.getAuthorFeatureList(), itemList,
                        x -> NumberUtils.parseNumber(x.authorId(), Long.class), x -> x.authorId() != null,
                        CommonUADSItemAttrInvoker::new);
            }

            waitForAllSafely(futures);
        }
        catch (Exception e) {
            LogUtil.error("fetch item attr item service error", e);
        }
    }

    protected void fetchItemAttrUADSClient(List<BasicRecallItem> itemList) {
        try {
            List<Future<Integer>> futures = new ArrayList<>();

            if (itemAttrConfig.getContentItemFeature() != null
                    && CollectionUtil.isNotEmpty(itemAttrConfig.getContentItemFeature().getFeatureList())) {
                addFeatureTaskIfConfigured(futures, itemAttrConfig.getContentItemFeature(), itemList,
                        x -> NumberUtils.parseNumber(x.recallItemId(), Long.class), x -> x.recallItemId() != null,
                        CommonUADSItemAttrV2Invoker::new);
            }

            if (CollectionUtil.isNotEmpty(itemAttrConfig.getSkuFeatureList())) {
                addFeatureTaskIfConfigured(futures, itemAttrConfig.getSkuFeatureList(),
                        itemList.stream().filter(x -> x.subItemId() != null).collect(Collectors.toList()),
                        x -> NumberUtils.parseNumber(x.subItemId(), Long.class), x -> true,
                        CommonUADSItemAttrV2Invoker::new);
            }

            if (itemAttrConfig.getAuthorFeatureList() != null
                    && CollectionUtil.isNotEmpty(itemAttrConfig.getAuthorFeatureList().getFeatureList())) {
                addFeatureTaskIfConfigured(futures, itemAttrConfig.getAuthorFeatureList(), itemList,
                        x -> NumberUtils.parseNumber(x.authorId(), Long.class), x -> x.recallItemId() != null,
                        CommonUADSItemAttrV2Invoker::new);

            }
            waitForAllSafely(futures);
        }
        catch (Exception e) {
            LogUtil.error("fetch item attr uads client error", e);
        }
    }

    protected void addFeatureTaskIfConfigured(List<Future<Integer>> futures, ItemFeatureListConfig featureConfig,
            List<BasicRecallItem> items, Function<BasicRecallItem, Long> idExtractor, Predicate<BasicRecallItem> filter,
            Function<String, CommonUADSItemAttrInvoker> invokerFactory) {
        addFeatureTaskIfConfigured(futures, Collections.singletonList(featureConfig), items, idExtractor, filter,
                invokerFactory);
    }

    protected void addFeatureTaskIfConfigured(List<Future<Integer>> futures,
            List<ItemFeatureListConfig> featureConfigList, List<BasicRecallItem> items,
            Function<BasicRecallItem, Long> idExtractor, Predicate<BasicRecallItem> filter,
            Function<String, CommonUADSItemAttrInvoker> invokerFactory) {

        if (CollectionUtils.isEmpty(featureConfigList) || items.isEmpty()) {
            return;
        }

        List<BasicRecallItem> filteredItems = items.stream().filter(filter).collect(Collectors.toList());
        if (filteredItems.isEmpty()) {
            return;
        }

        Map<Long, List<BasicRecallItem>> idMap = filteredItems.stream().collect(Collectors.groupingBy(idExtractor));

        for (ItemFeatureListConfig config : featureConfigList) {
            CommonUADSItemAttrInvoker invoker = invokerFactory.apply(getRecallConfig().getDataSource());
            invoker.setItemFeatureListConfig(config);
            invoker.setRecallConfig(getRecallConfig());
            invoker.setUseUADSNewSdk(itemAttrConfig.isUseUADSClient());
            invoker.buildParam();
            futures.add(fetchOneTypeItemAttr(idMap, invoker, config.getItemType().name()));
        }

    }

    protected void waitForAllSafely(List<Future<Integer>> futures) {
        try {
            waitForAllWithTimeout(futures, getRecallConfig().getTimeout());
        }
        catch (Exception e) {
            if (e instanceof TimeoutException) {
                LogUtil.warn("task timeout {}", e.getMessage());
            }
            else {
                LogUtil.warn("task complete error", e);
            }
        }
    }

    protected Future<Integer> fetchOneTypeItemAttr(Map<Long, List<BasicRecallItem>> idMap,
            CommonUADSItemAttrInvoker invoker, String itemType) {
        return executor.submit(() -> {
            try {
                invoker.setItemIds(new ArrayList<>(idMap.keySet()));
                List<Long> lackIds = new ArrayList<>();
                Map<Long, Map<String, Object>> result = invoker.doInvoke().orElse(Maps.newHashMap());
                idMap.forEach((id, value) -> {
                    Map<String, Object> itemAttr = result.get(id);
                    if (itemAttr != null) {
                        value.forEach(t -> {
                            t.extData().putAll(itemAttr);
                        });
                    }
                    else {
                        lackIds.add(id);
                    }
                });
                LogUtil.info("get {} attr lack ids: {}", itemType, lackIds);
                return lackIds.size();
            }
            catch (Exception e) {
                LogUtil.error("fetch item attr error", e);
            }
            return -1;
        });
    }

    protected void waitForAllWithTimeout(List<Future<Integer>> futures, long totalTimeoutMs)
            throws TimeoutException, ExecutionException, InterruptedException {
        long startTime = System.currentTimeMillis();
        long remainingTime = totalTimeoutMs;
        for (Future<Integer> future : futures) {
            if (remainingTime <= 0) {
                throw new TimeoutException("Total timeout exceeded " + totalTimeoutMs + " while waiting for futures");
            }
            try {
                future.get(remainingTime, TimeUnit.MILLISECONDS);
            }
            catch (TimeoutException e) {
                future.cancel(true);
                throw new TimeoutException("Timeout waiting for one of the futures");
            }
            finally {
                remainingTime = totalTimeoutMs - (System.currentTimeMillis() - startTime);
            }
        }
    }

}
