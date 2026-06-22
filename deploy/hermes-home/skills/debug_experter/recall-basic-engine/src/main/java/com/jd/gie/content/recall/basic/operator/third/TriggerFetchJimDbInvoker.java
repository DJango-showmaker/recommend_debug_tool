package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.util.CommonMethods;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.third.JimDbMultiMGetInvoker;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Slf4j
public class TriggerFetchJimDbInvoker extends JimDbMultiMGetInvoker {

    private BasicRecallInvokeParam triggerInvokeParam;

    public TriggerFetchJimDbInvoker(String jimDbSource) {
        super(jimDbSource);
    }

    public void setTriggerInvokeParam(BasicRecallInvokeParam invokeParam) {
        triggerInvokeParam = invokeParam;
        setInvokerParam(invokeParam);
    }

    @Override
    public Opt16<DataSet<Row>> responseParse(Opt16<List<String>> values) {
        return Opt16.ofTry(() -> getRowDataSet(values)).ifFail(t -> LogUtil.error("jimdb响应解析失败"));
    }

    @NotNull
    private DataSet<Row> getRowDataSet(Opt16<List<String>> values) {
        if (!values.isPresent()) {
            return DataSet.EMPTY_DS;
        }
        List<Row> rows = new ArrayList<>(values.get().size());
        for (String str : values.get()) {
            if (Objects.nonNull(str)) {
                DataSet<Row> temp = CommonMethods.parseStrByPattern(triggerInvokeParam.valueReplace(), str, type);
                rows.addAll(temp.getData());
            }
        }
        return DataSet.toDS(rows);
    }

}
