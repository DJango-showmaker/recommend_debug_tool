package com.jd.gie.content.recall.basic.operator.utils.vearch;

import com.jd.gie.content.recall.basic.constants.StrSymbolEnum;
import com.jd.gie.content.recall.basic.model.HttpConfig;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class VearchMetaInfo {

    private String userName;

    private String passWord;

    private String dbName;

    private String spaceName;

    /**
     * 表别名及其配置 Key: 别名名称 Value: 别名管理配置
     */
    private Map<String, VearchAliasConfig> spaceAlias;

    // 需要添加认证信息
    private HttpConfig httpConfig;

    public static String buildKey(String db, String spaceName) {
        return String.join(StrSymbolEnum.WELL_SYMBOL.code, db, spaceName);
    }

}
