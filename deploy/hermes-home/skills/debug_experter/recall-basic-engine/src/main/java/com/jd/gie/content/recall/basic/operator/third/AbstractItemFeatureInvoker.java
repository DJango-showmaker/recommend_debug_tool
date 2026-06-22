package com.jd.gie.content.recall.basic.operator.third;

import com.jd.datacenter.api.ItemDataService;
import com.jd.datacenter.api.UserDataService;
import com.jd.framework.thread.core.spring.DongThreadPoolTaskExecutorBean;
import com.jd.gie.content.recall.basic.model.UADSDataSourceConfig;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.operator.utils.BeansHolder;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.framework.common.config.operators.DataSourceType;
import com.jd.gie.framework.common.config.operators.FeatureSourceConfig;
import com.jd.gie.framework.common.config.operators.JsfConfig;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ThreadUtils;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.gie.framework.infrastructure.third.AbstractInvoker;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;

@Slf4j
@Data
public abstract class AbstractItemFeatureInvoker<T, R, S> extends AbstractInvoker<T, R, S> {

    /**
     * 特征源
     */
    private String featureSource;

    /**
     * clientId
     */
    private String clientId;

    /**
     * posId
     */
    private Integer posId;

    /**
     * token 和 clientId 二选一
     */
    private String token;

    /**
     * 特征列表
     */
    private List<FieldNameEnum> features;

    /**
     * {@link UserDataService} or {@link ItemDataService}
     */
    private Object service;

    private String dataSource;

    private UADSDataSourceConfig sourceConfig;

    private boolean useUADSNewSdk;

    public static final ExecutorService ITEM_SERVICE_EXECUTOR = ThreadUtils.ioExecutorService(40, 160,
            new ArrayBlockingQueue<>(500), "uadsItemServiceExecutor");

    protected ExecutorService executor;

    public AbstractItemFeatureInvoker() {
    }

    public AbstractItemFeatureInvoker(String source) {
        featureSource = source;
        try {
            DongThreadPoolTaskExecutorBean executorService = SpringUtils.getBean("uadsItemServiceExecutor");
            if (executorService != null) {
                executor = executorService.getThreadPoolExecutor();
            }
            else {
                executor = ITEM_SERVICE_EXECUTOR;
            }
        }
        catch (Exception e) {
            LogUtil.warn("build item attr fetch thread pool failed, use default", e);
            executor = ITEM_SERVICE_EXECUTOR;
        }
    }

    public void buildParam() {
        FeatureSourceConfig featureSourceConfig = JsonUtils
            .getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(), this.featureSource,
                    FeatureSourceConfig.class)
            .get();
        this.dataSource = featureSourceConfig.getDataSource();
        if (this.dataSource == null) {
            LogUtil.error("Failed to get dataSource, {} {}", ContextUtils.getNodeId(), featureSource);
            return;
        }
        if (useUADSNewSdk) {
            sourceConfig = JsonUtils
                .getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(), this.dataSource,
                        UADSDataSourceConfig.class)
                .get();
            this.clientId = sourceConfig.getClientId();
            this.posId = sourceConfig.getPosId();
            this.token = sourceConfig.getToken();
            sourceConfig.setClusterRoom(BeansHolder.getInstance().getEnvHolder().getClusterRoom());
        }
        else {
            this.clientId = featureSourceConfig.getClientId();
            this.posId = featureSourceConfig.getPosId();
            this.token = featureSourceConfig.getToken();
        }
    }

    @Override
    public Opt16<S> doInvoke() {
        if (useUADSNewSdk) {
            if (sourceConfig != null) {
                try {
                    service = BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.UADS,
                            sourceConfig);
                }
                catch (Exception e) {
                    LogUtil.error("create jsf client error, dataSource:{}", dataSource, e);
                }
                return super.doInvoke();
            }
            else {
                LogUtil.error("Failed to get uads sdk service config, {} {}", ContextUtils.getNodeId(), featureSource);
                return Opt16.empty();
            }
        }
        else {
            this.service = JsonUtils
                .getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(), dataSource, JsfConfig.class,
                        DataSourceType.JSF)
                .get();
            return super.doInvoke();
        }
    }

}
