package com.jd.gie.content.recall.basic.operator.third;

import com.jd.datacenter.api.ItemDataService;
import com.jd.datacenter.model.proto.item.ItemServiceRequestProto;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RecallMonitorUtils;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Constants;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ThreadUtils;
import com.jd.gie.framework.infrastructure.third.ItemFeatureInvoker;
import com.jd.jsf.gd.error.ClientTimeoutException;
import com.jd.jsf.gd.error.RpcException;
import com.jd.ninen.repo.jimdbDataTool.util.CompletableFutureExpandUtils;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 商品特征调用基类
 */
@Data
@Slf4j
public class RecallItemFeatureInvoker extends ItemFeatureInvoker {

    private static ExecutorService ItemFeatureThreadExecutor = ThreadUtils.ioExecutorService(64, 128,
            new ArrayBlockingQueue<>(512), "ItemFeatureExecutor");

    protected static final String itemDataServiceRequestUmpKey = "recall.basic.item.data.service.request";

    private int timeout = 40;

    public RecallItemFeatureInvoker() {
        super();
    }

    public RecallItemFeatureInvoker(String source) {
        super(source);
    }

    @Override
    public Opt16<List<ItemServiceRequestProto.ItemServiceResponse>> invoke(
            List<ItemServiceRequestProto.ItemServiceRequest> requests) {
        MethodExecutionWatcher callerInfo = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(itemDataServiceRequestUmpKey), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        List<CompletableFuture<ItemServiceRequestProto.ItemServiceResponse>> itemServiceRespList = requests.stream()
            .map((request) -> CompletableFuture.supplyAsync(() -> {
                try {
                    return ((ItemDataService) this.getService()).getData(request);
                }
                catch (Exception var7) {
                    if (var7 instanceof RpcException && var7.getCause() instanceof ClientTimeoutException) {
                        LogUtil.error("调用ItemDataService超时 {}", var7.getMessage());
                    }
                    else {
                        LogUtil.error("调用ItemDataService失败,参数:{}", Constants.JSONFORMAT.printToString(request), var7);
                    }
                }
                return null;
            }, ItemFeatureThreadExecutor))
            .map((cf) -> CompletableFutureExpandUtils.orTimeout(cf, this.timeout, TimeUnit.MILLISECONDS))
            .collect(Collectors.toList());

        try {
            CompletableFuture.allOf(itemServiceRespList.toArray(new CompletableFuture[0]))
                .get(this.timeout, TimeUnit.MILLISECONDS);
        }
        catch (Exception var8) {
            MertricProvider.faultWatcher(callerInfo);
            LogUtil.warn("从统一数据服务中心获取商品特征error", var8);
        }
        finally {
            MertricProvider.closeWatcher(callerInfo);
        }

        return Opt16.ofEmptyAble(itemServiceRespList).map((list) -> list.stream().map((cf) -> {
            try {
                return cf.get();
            }
            catch (Exception var2) {
                return null;
            }
        }).filter(Objects::nonNull).collect(Collectors.toList()));
    }

}