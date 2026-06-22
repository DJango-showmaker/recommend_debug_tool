package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Data
public class DefaultDataGeneralTriggerProcessor extends DefaultGeneralTriggerProcessor {

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(MaterialItems.class);
        if (vertex.getAnonymousEmitSize() > 0) {
            vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        }
        else {
            vertex.getNamedEmit(0).declareType(MaterialItems.class);
        }
        return true;
    }

    @Override
    public int doProcess() {
        MaterialItems anonymousInput = getAnonymousInput(MaterialItems.class, 0);
        if (anonymousInput == null) {
            LogUtil.warn("get object input null");
            return emitOutputData(null, 0, MaterialItems.class, 0);
        }
        return processWithMaterialItems(anonymousInput);
    }

}
