package com.jd.gie.content.recall.basic;

import cn.hutool.core.util.ObjectUtil;
import com.jd.component.donglog.log.DongLogger;
import com.jd.framework.boot.core.DongApplication;
import com.jd.framework.magicbox.loader.starter.DongBoot;
import lombok.extern.slf4j.Slf4j;
import manifold.util.NecessaryEvilUtil;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.ImportResource;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.concurrent.CountDownLatch;

@ImportResource(locations = { "classpath:applicationContext-config.xml" })
@SpringBootApplication
@EnableScheduling
@EnableAspectJAutoProxy(proxyTargetClass = true)
@ComponentScan(basePackages = { "com.jd.gie", "com.jd.ninen", "com.jd.rec.content.anyflow" },
        excludeFilters = {
                @ComponentScan.Filter(type = FilterType.REGEX, pattern = "com\\.jd\\.ninen\\.recommend\\..*") })
@MapperScan("com.jd.ninen.graphengine.graphloader.dao.mapper")
@Slf4j
public class GieApplication {

    static {
        System.setProperty("io.netty.tryReflectionSetAccessible", "true");
        System.setProperty("titan.profiler.shade.io.netty.tryReflectionSetAccessible", "true");
        System.setProperty("pfinder.shade.io.netty.tryReflectionSetAccessible", "true");
        System.setProperty("ump.profiler.shade.io.netty.tryReflectionSetAccessible", "true");
        System.setProperty("com.jimdb.io.netty.tryReflectionSetAccessible", "true");
        System.setProperty("aws.java.v1.disableDeprecationAnnouncement", "true");
        NecessaryEvilUtil.bypassJava9Security();
    }

    public static void main(String[] args) throws InterruptedException {
        DongBoot.run(args);
        DongLogger log = DongLogger.getLogger(GieApplication.class);
        DongApplication.run(GieApplication.class, args);
        try {
            new CountDownLatch(1).await();
        }
        catch (InterruptedException e) {
            log.error("{}", ObjectUtil.toString(e));
            throw e;
        }
    }

}
