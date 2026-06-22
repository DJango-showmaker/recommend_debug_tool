package com.jd.gie.content.recall.basic.operator.processor.common;

import com.jd.gie.content.recall.basic.operator.utils.config.BlacklistDictManager;
import org.junit.Assert;
import org.junit.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.mockito.Mockito.when;

public class CommonFilterProcessorTest {

    @Test
    public void testGetBlacklistSetByContextFilterKey() {
        BlacklistDictManager dictManager = Mockito.mock(BlacklistDictManager.class);
        when(dictManager.getBlacklist("live_entry_recall_filter_sensitive_cid3"))
            .thenReturn(new HashSet<>(Arrays.asList("100", "200")));

        TestableCommonFilterProcessor processor = new TestableCommonFilterProcessor();
        processor.setContextFilterKey("live_entry_recall_filter_sensitive_cid3");
        processor.setBlacklistDictManagerForTest(dictManager);

        Set<String> result = processor.resolveBlacklistSet();

        Assert.assertEquals(new HashSet<>(Arrays.asList("100", "200")), result);
    }

    @Test
    public void testGetBlacklistSetMissingContextFilterKey() {
        TestableCommonFilterProcessor processor = new TestableCommonFilterProcessor();
        processor.setContextFilterKey(null);

        Assert.assertNull(processor.resolveBlacklistSet());
    }

    private static class TestableCommonFilterProcessor extends CommonFilterProcessor {

        void setContextFilterKey(String contextFilterKey) {
            com.jd.gie.content.recall.basic.model.data.FilterOperationConfig config = new com.jd.gie.content.recall.basic.model.data.FilterOperationConfig();
            config.setContextFilterKey(contextFilterKey);
            setFilterOperationConfig(config);
        }

    }

}
