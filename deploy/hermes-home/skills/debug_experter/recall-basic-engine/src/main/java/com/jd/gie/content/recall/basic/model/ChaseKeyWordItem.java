package com.jd.gie.content.recall.basic.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * extend.chaseKeyWord 单条记录：sku_id|query|timestamp；多条逗号分隔。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChaseKeyWordItem {

    /** SKU 编号 */
    private String skuId;

    /** 搜索词 */
    private String query;

    /** 时间戳 */
    private String timestamp;

    /**
     * 解析整段 chaseKeyWord：逗号分隔多条，每条 sku_id|query|timestamp。
     */
    public static List<ChaseKeyWordItem> parseList(String chaseKeyWord) {
        if (StringUtils.isBlank(chaseKeyWord)) {
            return Collections.emptyList();
        }
        List<ChaseKeyWordItem> out = new ArrayList<>();
        for (String segment : chaseKeyWord.split("\\|")) {
            String s = segment.trim();
            if (s.isEmpty()) {
                continue;
            }
            String[] parts = s.split(",", 3);
            if (parts.length < 3) {
                continue;
            }
            String sid = parts[0].trim();
            if (StringUtils.isBlank(sid)) {
                continue;
            }
            out.add(new ChaseKeyWordItem(sid, parts[1].trim(), parts[2].trim()));
        }
        return out;
    }

    /** 从已解析列表提取所有 skuId（顺序与 parseList 一致）。 */
    public static List<String> skuIdList(List<ChaseKeyWordItem> items) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        return items.stream().map(ChaseKeyWordItem::getSkuId).collect(Collectors.toList());
    }

}
