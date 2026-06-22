// package com.jd.gie.content.recall.basic.framework;
//
// import com.jd.gie.content.recall.basic.framework.impl.FileJsonLoader;
// import com.jd.gie.framework.infrastructure.third.JimDbMgetInvoker;
// import org.apache.tools.ant.types.CharSet;
// import org.junit.jupiter.api.Assertions;
// import org.junit.jupiter.api.Nested;
// import org.junit.jupiter.api.Test;
// import org.junit.jupiter.api.extension.ExtendWith;
// import org.mockito.junit.jupiter.MockitoExtension;
// import org.springframework.test.util.ReflectionTestUtils;
//
// import static org.junit.jupiter.api.Assertions.assertArrayEquals;
// import static org.junit.jupiter.api.Assertions.assertEquals;
// import static org.mockito.ArgumentMatchers.eq;
//
/// **
// * @author wangyaolin1
// * @date 2025/5/30 15:10
// */
// @ExtendWith(MockitoExtension.class)
// class FileJsonLoaderTest {
//
// @Nested
// class JsonReadTests {
//
// @Test
// void test1() {
// String jsonStr =
// "{\"graph\":{\"name\":\"biz-live-default-recall\",\"version\":\"1.0.0\",\"processors\":[{\"name\":\"requestProcessor\",\"opClassName\":\"com.jd.gie.content.recall.basic.operator.processor.RequestAnalysisProcessor\",\"depends\":[{\"name\":\"request\",\"to\":\"request\"}],\"emits\":[{\"name\":\"process_ctx\"}]},{\"name\":\"ub_longterm_interest_sku_trigger\",\"class\":\"com.jd.gie.content.recall.basic.operator.processor.TriggerFetchProcessor\",\"option\":\"ub_longterm_sku_trigger_config\",\"depends\":[{\"name\":\"process_ctx\",\"to\":\"process_ctx\"}],\"emits\":[{\"name\":\"ub_longterm_sku_trigger\",\"to\":\"ub_longterm_sku_trigger\"}]},{\"name\":\"ub_longterm_sku_recall_result\",\"class\":\"com.jd.gie.content.recall.basic.operator.processor.KVScanProcessor\",\"option\":\"ub_longterm_sku_recall_config\",\"depends\":[{\"name\":\"ub_longterm_sku_trigger\",\"to\":\"ub_longterm_sku_trigger\"}],\"emits\":[{\"name\":\"ub_longterm_sku_recall_result\",\"to\":\"ub_longterm_sku_recall_result\"}]},{\"name\":\"ub_longterm_sku_recall_result\",\"class\":\"com.jd.gie.content.recall.basic.operator.processor.AppDebugFlowProcessor\",\"option\":\"basic_recall_debug_config\",\"depends\":[{\"name\":\"ub_longterm_sku_recall_result\",\"to\":\"ub_longterm_sku_recall_result\"}],\"emits\":[{\"name\":\"basic_recall_result\",\"to\":\"basic_recall_result\"}]}]}}";
//
// String newjson =
// "{\"name\":\"biz-live-default-recall\",\"version\":\"1.0.0\",\"processors\":[{\"name\":\"requestProcessor\",\"opClassName\":\"com.jd.gie.content.recall.basic.operator.processor.RequestAnalysisProcessor\",\"depends\":[{\"name\":\"request\",\"to\":\"request\"}],\"emits\":[{\"name\":\"process_ctx\"}]},{\"name\":\"ub_longterm_interest_sku_trigger\",\"class\":\"com.jd.gie.content.recall.basic.operator.processor.TriggerFetchProcessor\",\"option\":\"ub_longterm_sku_trigger_config\",\"depends\":[{\"name\":\"process_ctx\",\"to\":\"process_ctx\"}],\"emits\":[{\"name\":\"ub_longterm_sku_trigger\",\"to\":\"ub_longterm_sku_trigger\"}]},{\"name\":\"ub_longterm_sku_recall_result\",\"class\":\"com.jd.gie.content.recall.basic.operator.processor.KVScanProcessor\",\"option\":\"ub_longterm_sku_recall_config\",\"depends\":[{\"name\":\"ub_longterm_sku_trigger\",\"to\":\"ub_longterm_sku_trigger\"}],\"emits\":[{\"name\":\"ub_longterm_sku_recall_result\",\"to\":\"ub_longterm_sku_recall_result\"}]},{\"name\":\"ub_longterm_sku_recall_result\",\"class\":\"com.jd.gie.content.recall.basic.operator.processor.AppDebugFlowProcessor\",\"option\":\"basic_recall_debug_config\",\"depends\":[{\"name\":\"ub_longterm_sku_recall_result\",\"to\":\"ub_longterm_sku_recall_result\"}],\"emits\":[{\"name\":\"basic_recall_result\",\"to\":\"basic_recall_result\"}]}]}";
// FileJsonLoader fileJsonLoader = new FileJsonLoader();
// fileJsonLoader.parseJson(newjson.getBytes());
// assertEquals(1, fileJsonLoader.getJsonMap().size());
// }
//
// }
//
// }