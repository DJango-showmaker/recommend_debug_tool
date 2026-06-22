package com.jd.gie.content.recall.basic.api;

import cn.hutool.extra.spring.SpringUtil;
import com.google.common.collect.Maps;
import com.jd.fastjson.JSON;
import com.jd.fastjson.JSONObject;
import com.jd.gie.content.recall.basic.operator.utils.BeansHolder;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.StringObjectMapTypeReference;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.rec.anyflow.Graph;
import com.jd.rec.anyflow.GraphBuilder;
import com.jd.rec.content.anyflow.framework.BizDUCCHolder;
import com.jd.rec.content.anyflow.framework.ExecuteAnyFlowWrapper;
import com.jd.rec.content.anyflow.framework.model.Constants;
import com.jd.rec.content.anyflow.framework.model.GlobalGraphConf;
import io.vavr.Lazy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@RestController
public class GraphInfoController {

    private final Lazy<Opt16<ExecuteAnyFlowWrapper>> executeWrapper = Lazy
        .of(() -> Opt16.ofTry(() -> SpringUtil.getBean(ExecuteAnyFlowWrapper.class), true)
            .ifFail(t -> log.error("{}.class not found in Spring!", ExecuteAnyFlowWrapper.class.getName())));

    /**
     * 获取图信息
     * @param graphId 图ID
     * @param version 版本
     * @return 图信息
     */
    @GetMapping("/getGraphInfo")
    public String getGraphInfo(@RequestParam String graphId, @RequestParam String version) {
        try {
            GraphBuilder graphBuilder = executeWrapper.get()
                .map(egw -> egw.getGraphBuilder(graphId, version))
                .orElse(null);
            if (graphBuilder == null) {
                log.error("not found graph builder, {}@{}", graphId, version);
                return "";
            }
            String graphContent = executeWrapper.get().map(egw -> egw.getGraphContent(graphId, version)).orElse(null);
            if (graphContent == null) {
                log.error("not found graph content, {}@{}", graphId, version);
                return "";
            }
            JSONObject graphJson = JSON.parseObject(graphContent);
            if (!graphJson.get("name").equals(graphId)) {
                return "graph id not match graph content";
            }
            if (!graphJson.get("version").equals(version)) {
                return "graph version not match graph content";
            }
            Map<String, String> idClassMapping = graphJson.getJSONArray("processors")
                .stream()
                .map(e -> (JSONObject) e)
                .collect(Collectors.toMap(e -> e.getString("id"), e -> e.getString("opClassName")));
            graphBuilder.forEachVertex(vertex -> {
                Object originOption = vertex.getOption();
                Map<String, Object> config = FlowProcessor.parseConfig(originOption);
                if (config == null) {
                    config = new HashMap<>();
                    config.put("originOption", originOption);
                }
                config.put("processorClass", idClassMapping.get(vertex.getName()));
                if (originOption instanceof String) {
                    config.put("config_ducc_key", originOption);
                }
                vertex.option(JSONObject.toJSONString(config));
            });
            return graphBuilder.toDot();
        }
        catch (Exception e) {
            log.error("get graph:{}@{} detail info error", graphId, version, e);
            return "";
        }
    }

    @GetMapping("/check")
    public Map<String, Object> healthCheck() {
        Map<String, Object> response = new HashMap<>();
        response.put("status", "ACTIVE");
        response.put("message", "服务运行正常");
        response.put("timestamp", System.currentTimeMillis());
        return response;
    }

}