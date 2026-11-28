package com.requiem.pet;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class IntervalValueTest {
    @Test public void secondsMinutesAndHoursSurviveConfigRoundTrips() throws Exception {
        for (int seconds : new int[]{1, 45, 7 * 60, 2 * 3600, 24 * 3600}) {
            JSONObject saved = new JSONObject(JsonData.object("intervalSeconds", seconds).toString());
            assertEquals(seconds, IntervalValue.configSeconds(saved, "intervalSeconds", "interval", 600));
        }
    }
    @Test public void legacyMinutesMigrateWithoutChangingUserTiming() {
        assertEquals(120, IntervalValue.legacyMinutes(2, 10));
        assertEquals(600, IntervalValue.legacyMinutes(10, 10));
        assertEquals(7200, IntervalValue.legacyMinutes(120, 30));
        assertEquals(1800, IntervalValue.legacyMinutes(0, 30));
        assertEquals(1800, IntervalValue.legacyMinutes(Integer.MAX_VALUE, 30));
        assertEquals(420, IntervalValue.configSeconds(JsonData.object("interval", 7), "intervalSeconds", "interval", 600));
        assertEquals(600, IntervalValue.configSeconds(new JSONObject(), "intervalSeconds", "interval", 600));
        assertEquals(45, IntervalValue.configSeconds(JsonData.object("intervalSeconds", 45, "interval", 10), "intervalSeconds", "interval", 600));
    }
    @Test public void invalidValuesCannotBeSilentlyTruncatedOrOverflow() {
        for (double seconds : new double[]{0, -1, 86401, 1.5, Double.NaN, Double.POSITIVE_INFINITY, Integer.MAX_VALUE}) {
            try { IntervalValue.requireSeconds(seconds); fail(); } catch (IllegalArgumentException expected) { }
        }
        for (Object value : new Object[]{"45", true, JSONObject.NULL, 1.5, 1e30}) {
            try { IntervalValue.configSeconds(JsonData.object("intervalSeconds", value), "intervalSeconds", "interval", 600); fail(); }
            catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void proactiveSchedulerHonorsArbitrarySecondsAndDoesNotApplyOldMinimum() {
        long start = 1_700_000_000_000L;
        ProactivePolicy policy = new ProactivePolicy(); policy.attempted(start);
        assertFalse(policy.eligible(start + 44999, 12, 45, true, true, false, true, false, false, false));
        assertTrue(policy.eligible(start + 45000, 12, 45, true, true, false, true, false, false, false));
        policy.attempted(start);
        assertFalse(policy.eligible(start + 999, 12, 1, true, true, false, true, false, false, false));
        assertTrue(policy.eligible(start + 1000, 12, 1, true, true, false, true, false, false, false));
        assertFalse(policy.eligible(start + 7200000 - 1, 12, 7200, true, true, false, true, false, false, false));
        assertTrue(policy.eligible(start + 7200000, 12, 7200, true, true, false, true, false, false, false));
    }
    @Test public void naturalConversationUsesTheCustomIntervalAcrossRestart() {
        long start = 1_700_000_000_000L;
        ConversationTopics topics = new ConversationTopics("{}", start);
        assertFalse(topics.eligible(start + 44999, 45)); assertTrue(topics.eligible(start + 45000, 45));
        topics.attempted(start + 45000);
        topics = new ConversationTopics(topics.serialize(), start + 46000);
        assertFalse(topics.eligible(start + 89999, 45)); assertTrue(topics.eligible(start + 90000, 45));
    }
    @Test public void simultaneousGuardsUseTheLongerConfiguredInterval() {
        long start = 1_700_000_000_000L;
        ProactivePolicy proactive = new ProactivePolicy(); proactive.attempted(start);
        ConversationTopics casual = new ConversationTopics("{}", start);
        assertTrue(proactive.eligible(start + 45000, 12, 45, true, true, false, true, false, false, false));
        assertFalse(casual.eligible(start + 45000, 420));
        assertTrue(proactive.eligible(start + 420000, 12, 45, true, true, false, true, false, false, false));
        assertTrue(casual.eligible(start + 420000, 420));
        assertFalse(proactive.eligible(start + 45000, 12, 420, true, true, false, true, false, false, false));
        assertTrue(casual.eligible(start + 45000, 45));
    }
}
