package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.exceptions.ExceptionUtil;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.core.model.consts.StringPool;
import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.third.Invoker;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.function.Function;

import static com.jd.gie.framework.common.config.consts.ConstantsFrame.MVEL_PREFIX;

@Slf4j
public abstract class AbstractInvoker<T, R, S> implements Invoker<T, R, S> {

    public AbstractInvoker() {
    }

    /**
     * bizId
     */
    @Setter
    protected String bizId;

    @Setter
    private MetricTag[] watchTags;

    /**
     * invoke 前置处理
     */
    public Function<T, Boolean> preInvoke;

    /**
     * invoke 后置处理
     */
    public Function<Opt16<R>, Boolean> postInvoke;

    public static String formatSourceName(String str) {
        for (int i = str.length() - 1; i >= 0; i--) {
            if (str.charAt(i) == StringPool.C_COLON) {
                return str.substring(i + 1);
            }
        }
        return org.apache.commons.lang3.StringUtils.removeStart(str, MVEL_PREFIX);
    }

    /**
     * 获取数据源
     * @return {@link String }
     */
    public abstract String getDataSource();

    /**
     * 获取名称
     * @return {@link String }
     */
    public String getName() {
        return this.getClass().getSimpleName();
    }

    @Override
    public Opt16<S> doInvoke() {
        T t = requestParse();
        if (preInvoke != null && !preInvoke.apply(t)) {
            return Opt16.empty();
        }
        Opt16<R> opt16 = Opt16.empty();
        Opt16<S> opt16Result;
        try {

            try {
                opt16 = invoke(t);
                if (opt16.isEmpty()) {
                    LogUtil.info("invoke result empty");
                }
                else {
                    R r = opt16.get();
                    if (r instanceof DataSet) {
                        DataSet<Row> dataSet = (DataSet<Row>) r;
                        if (dataSet.isEmpty()) {
                            LogUtil.info("dataset result empty");
                        }
                    }
                }
            }
            catch (Exception e) {
                LogUtil.error("doInvoke error", ExceptionUtil.wrapRuntime(e));
            }

            if (postInvoke != null && !postInvoke.apply(opt16)) {
                return Opt16.empty();
            }
            opt16Result = responseParse(opt16);

        }
        catch (Exception e) {
            LogUtil.error("doInvoke error", e);
            throw e;
        }
        return opt16Result;
    }

}
