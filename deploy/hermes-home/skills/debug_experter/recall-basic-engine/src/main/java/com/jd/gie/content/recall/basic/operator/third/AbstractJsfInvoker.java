package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.operators.JsfConfig;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.gie.framework.infrastructure.third.AbstractInvoker;
import com.jd.jsf.gd.util.Constants;
import com.jd.jsf.gd.util.RpcContext;
import lombok.Getter;
import lombok.Setter;

@Setter
public abstract class AbstractJsfInvoker<T, R, S> extends AbstractInvoker<T, R, S> {

    protected JsfConfig jsfConfig;

    private String jsfSource;

    @Getter
    private Object service;

    protected static final String requestUmpKey = "recall.basic.common.jsf.service.request";

    protected static final String cacheHitUmpKey = "recall.basic.common.jsf.service.cache.hit";

    protected static final String cacheSizeUmpKey = "recall.basic.common.jsf.service.cache.size";

    protected CommonRecallConfig recallConfig;

    protected int defaultTimeout = 40;

    protected ProcessContext processContext;

    protected AbstractJsfInvoker() {
    }

    protected AbstractJsfInvoker(String dataSource) {
        this.jsfSource = dataSource;
    }

    protected AbstractJsfInvoker(JsfConfig jsfConfig) {
        this.jsfConfig = jsfConfig;
    }

    @Override
    public Opt16<S> doInvoke() {
        if (jsfConfig != null) {
            service = BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.JSF, jsfConfig);
            if (jsfConfig.getTimeout() > 0) {
                try {
                    RpcContext.getContext().setAttachment(Constants.HIDDEN_KEY_REQUEST_TIMEOUT, jsfConfig.getTimeout());
                    return super.doInvoke();
                }
                finally {
                    RpcContext.getContext().removeAttachment(Constants.HIDDEN_KEY_REQUEST_TIMEOUT);
                }
            }
            return super.doInvoke();
        }
        else {
            Opt16<JsfConfig> JsfConfigOpt = JsonUtils
                .getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(), jsfSource, JsfConfig.class);
            if (JsfConfigOpt.isPresent()) {
                JsfConfig jsfConfig = JsfConfigOpt.get();
                service = JsfConfigOpt
                    .map(config -> BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.JSF,
                            config))
                    .orElseThrow(RuntimeException::new, "构建jsf client失败,jsfSource:" + jsfSource);
                if (jsfConfig.getTimeout() > 0) {
                    try {
                        RpcContext.getContext()
                            .setAttachment(Constants.HIDDEN_KEY_REQUEST_TIMEOUT, jsfConfig.getTimeout());
                        return super.doInvoke();
                    }
                    finally {
                        RpcContext.getContext().removeAttachment(Constants.HIDDEN_KEY_REQUEST_TIMEOUT);
                    }
                }
                return super.doInvoke();
            }
            else {
                LogUtil.error("Failed to get jsf config, dataSource:{}", jsfSource);
                return Opt16.empty();
            }
        }
    }

    @Override
    public String getDataSource() {
        return jsfSource;
    }

    public String getDataSourceMonitorTag() {
        if (jsfSource == null || !jsfSource.contains("/")) {
            return jsfSource;
        }
        return jsfSource.substring(jsfSource.indexOf("/") + 1);
    }

}
