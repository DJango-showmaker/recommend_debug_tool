package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.AbstractESInvoker;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.third.VideoBoostESInvoker;
import com.jd.gie.content.recall.basic.operator.third.es.ESFilterItem;
import com.jd.gie.content.recall.basic.operator.third.es.queryutils.EsOperationType;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.rec.anyflow.GraphData;
import com.jd.rec.anyflow.GraphDependency;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

public class VideoCommonEsRecallProcessor extends CommonESRecallProcessor {

    private static final String TRIGGER_COUNT_CONFIG_KEY = "all_tag_num";

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        for (int i = 1; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
        }
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    protected AbstractESInvoker createESInvoker() {
        return new VideoBoostESInvoker(getRecallConfig().getDataSource());
    }

    @Override
    protected List<TriggerItem> getTriggerItems(ProcessContext processContext) {
        MaterialItems items = (MaterialItems) Optional.ofNullable(vertex.getAnonymousDependency(1))
            .map(GraphDependency::getTarget)
            .map(GraphData::getValue)
            .orElse(null);
        if (Objects.isNull(items)) {
            return Collections.emptyList();
        }
        return items.getTriggerItems();
    }

    @Override
    protected ProcessContext getProcessContext() {
        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);

        // 处理matchNameFields逻辑
        if (hasMatchNameFields()) {
            processMatchNameFields(processContext);
        }
        else {
            processIndexNameMapping(processContext);
        }

        // 处理trigger count配置
        processTriggerCount(processContext);

        return processContext;
    }

    /**
     * 检查是否有matchNameFields配置
     */
    private boolean hasMatchNameFields() {
        List<String> matchNameFields = getRecallConfig().getMatchNameFields();
        return matchNameFields != null && !matchNameFields.isEmpty();
    }

    /**
     * 处理matchNameFields逻辑：构建matchName并创建ESFilterItem
     */
    private void processMatchNameFields(ProcessContext processContext) {
        List<String> matchNameFields = getRecallConfig().getMatchNameFields();

        // 从请求中获取字段值并构建 matchName
        List<String> matchNameParts = matchNameFields.stream()
            .map(fieldName -> ProcessContextUtil.getValueFromProcessContext(processContext, fieldName))
            .filter(Opt16::isPresent)
            .map(value -> String.valueOf(value.get()))
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.toList());

        if (!matchNameParts.isEmpty()) {
            getRecallConfig().setMatchName(getRecallConfig().getMatchName() + "_" + String.join("_", matchNameParts));
        }

        // 将 matchNameFields 转换为 ESFilterItem 并添加到 requestFilterItems
        addMatchNameFieldsToFilterItems(matchNameFields);
    }

    private void addMatchNameFieldsToFilterItems(List<String> matchNameFields) {
        if (getRecallConfig().getRequestFilterItems() == null) {
            getRecallConfig().setRequestFilterItems(new ArrayList<>());
        }

        // 获取已存在的字段名集合，避免重复添加
        Set<String> existingFieldNames = getRecallConfig().getRequestFilterItems()
            .stream()
            .map(ESFilterItem::getEsFieldName)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        // 为每个 matchNameField 创建 ESFilterItem（仅当不存在时）
        List<ESFilterItem> filterItems = matchNameFields.stream()
            .filter(fieldName -> !existingFieldNames.contains(fieldName))
            .map(fieldName -> ESFilterItem.builder()
                .operationType(EsOperationType.EQ)
                .esFieldName(fieldName)
                .requestFieldName(fieldName)
                .required(false)
                .build())
            .collect(Collectors.toList());

        getRecallConfig().getRequestFilterItems().addAll(filterItems);
    }

    /**
     * 处理原有的index_name映射逻辑
     */
    private void processIndexNameMapping(ProcessContext processContext) {
        Opt16<Object> indexName = ProcessContextUtil.getValueFromProcessContext(processContext, "index_name");
        if (indexName.isPresent() && getRecallConfig().getDataSourceMapping() != null) {
            String indexNameKey = String.valueOf(indexName.get());
            String mappedIndexName = getRecallConfig().getDataSourceMapping().get(indexNameKey);
            if (mappedIndexName != null) {
                getRecallConfig().setIndexName(mappedIndexName);
                getRecallConfig().setMatchName(getRecallConfig().getMatchName() + "_" + mappedIndexName);
            }
        }
    }

    /**
     * 处理trigger count配置
     */
    private void processTriggerCount(ProcessContext processContext) {
        ProcessContextUtil.getValueFromProcessContext(processContext, TRIGGER_COUNT_CONFIG_KEY)
            .ifPresent(tagCount -> getRecallConfig().setTriggerCount(Integer.valueOf(String.valueOf(tagCount))));
    }

    @Override
    protected BasicRecallItem transESItemToBasicRecallItem(ProcessContext processContext, ESRecallItem esItem) {
        BasicRecallItem item = super.transESItemToBasicRecallItem(processContext, esItem);
        if (item == null) {
            return null;
        }

        Object tag = item.extData().get("tag");
        if (tag instanceof String) {
            String tagStr = ((String) tag).trim();
            if (!tagStr.isEmpty()) {
                String[] tags = tagStr.split(",");
                if (tags.length > 5) {
                    String truncated = String.join(",", Arrays.copyOf(tags, 5));
                    item.extData().put("tag", truncated);
                }
            }
        }

        String poolId = (String) item.extData().get("pool_id");
        if (StringUtils.isNotBlank(poolId) && poolId.contains(",")) {
            poolId = poolId.substring(0, poolId.indexOf(","));
        }
        item.poolId(poolId);
        return item;
    }

}
