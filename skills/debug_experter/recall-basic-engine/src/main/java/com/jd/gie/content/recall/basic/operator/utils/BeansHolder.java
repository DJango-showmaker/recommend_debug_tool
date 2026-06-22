package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.framework.infrastructure.common.DuccListener;
import com.jd.gie.framework.infrastructure.config.SkuStockAddressIndoDataReceiver;
import com.jd.rec.content.anyflow.framework.BizDUCCHolder;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;

@Getter
@Component
public class BeansHolder {

    @Getter
    private static BeansHolder instance;

    @Resource(name = "skuStockAddressIndoDataReceiver")
    private SkuStockAddressIndoDataReceiver skuStockAddressIndoDataReceiver;

    @Autowired
    private DuccListener duccListener;

    @Autowired
    private BizDUCCHolder duccHolder;

    @Autowired
    private EnvHolder envHolder;

    @Autowired
    private ApplicationConfigHolder applicationConfigHolder;

    public BeansHolder() {
    }

    @PostConstruct
    public void init() {
        BeansHolder.instance = this;
    }

}
