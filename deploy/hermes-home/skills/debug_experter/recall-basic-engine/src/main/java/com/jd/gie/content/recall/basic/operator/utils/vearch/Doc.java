package com.jd.gie.content.recall.basic.operator.utils.vearch;

import com.jd.gie.content.recall.basic.operator.utils.CamelCaseUtils;
import com.jd.gie.content.recall.basic.operator.utils.MD5Utils;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.Map;
import java.util.Objects;

public class Doc {

    // 唯一id
    private static final String u_id = "u_id";

    private static final String id = "_id";

    // 相关性分数 归一化后
    private static final String score = "_score";

    private String _id;

    private Map<String, Object> data;

    /**
     * 从db中获取doc
     * @param _data
     */
    public Doc(Map<String, Object> _data) {
        this.data = _data;
        this._id = (String) data.getOrDefault(id, "");
    }

    /**
     * 默认生成_id主键 有u_id 按期md5计算
     * @param _data
     */
    public Doc(Map<String, Object> _data, boolean genDefaultField) {
        this.data = _data;
        if (StringUtils.isBlank((String) data.get(id))) {
            if (StringUtils.isNotBlank((String) data.get(u_id))) {
                _id = MD5Utils.md5((String) data.get(u_id));
            }
            data.put(id, _id);
            data.remove(u_id);
        }
        if (Objects.isNull(data.get(BusinessEnum.CREATE_TIME.getCode()))) {
            data.put(BusinessEnum.CREATE_TIME.getCode(), System.currentTimeMillis());
        }
        if (Objects.isNull(data.get(BusinessEnum.UPDATE_TIME.getCode()))) {
            data.put(BusinessEnum.UPDATE_TIME.getCode(), System.currentTimeMillis());
        }
        this.data = CamelCaseUtils.formatMapKeyToUnderlineName(this.data);
    }

    public static boolean empty(Doc doc) {
        if (Objects.isNull(doc) || MapUtils.isEmpty(doc.data)) {
            return true;
        }
        return false;
    }

    /**
     * 输出原始map
     * @return
     */
    public Map<String, Object> getData() {
        return this.data;
    }

    /**
     * 输出驼峰命名map
     * @return
     */
    public Map<String, Object> getDocData() {
        return CamelCaseUtils.formatMapKeyToCamelCase(this.data);
    }

    public String getDocId() {
        return this._id;
    }

    public Double getScore() {
        return Double.valueOf(this.data.get(score).toString());
    }

}
