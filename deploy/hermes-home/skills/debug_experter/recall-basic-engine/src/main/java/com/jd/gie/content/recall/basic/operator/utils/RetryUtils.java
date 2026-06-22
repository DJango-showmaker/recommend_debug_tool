package com.jd.gie.content.recall.basic.operator.utils;

import java.util.concurrent.Callable;

public class RetryUtils {

    /**
     * 重试工具
     */
    public static <T> T execute(int retries, Callable<T> job) throws Exception {
        return (T) execute(retries, 0, job);
    }

    public static void execute(int retries, Runnable job) throws Exception {
        execute(retries, 0, job);
    }

    public static <T> T execute(int retries, long interval, Callable<T> job) throws Exception {
        for (int loop = 1; loop <= retries; ++loop) {
            try {
                return (T) job.call();
            }
            catch (Exception e) {
                if (loop >= retries) {
                    throw e;
                }
                if (interval > 0) {
                    Thread.sleep(interval);
                }
            }
        }
        return null;
    }

    public static void execute(int retries, long interval, Runnable job) throws Exception {
        for (int loop = 1; loop <= retries; ++loop) {
            try {
                job.run();
                return;
            }
            catch (Exception e) {
                if (loop >= retries) {
                    throw e;
                }
                if (interval > 0) {
                    Thread.sleep(interval);
                }
            }
        }
    }

}
