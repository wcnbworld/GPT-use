package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;import java.time.*;
public class WidgetThemeTest {
 private final ZoneId zone=ZoneId.of("Asia/Shanghai");
 private long time(String value){return LocalDateTime.parse(value).atZone(zone).toInstant().toEpochMilli();}
 @Test public void localMorningAndEveningBoundaries(){assertFalse(WidgetTheme.day(time("2026-10-12T05:59:59"),zone));assertTrue(WidgetTheme.day(time("2026-10-12T06:00:00"),zone));assertTrue(WidgetTheme.day(time("2026-10-12T17:59:59"),zone));assertFalse(WidgetTheme.day(time("2026-10-12T18:00:00"),zone));}
 @Test public void nextAlarmAlwaysUsesTheNextBoundary(){assertEquals(time("2026-10-12T06:00:00"),WidgetTheme.nextChange(time("2026-10-12T05:00:00"),zone));assertEquals(time("2026-10-12T18:00:00"),WidgetTheme.nextChange(time("2026-10-12T06:00:00"),zone));assertEquals(time("2026-10-13T06:00:00"),WidgetTheme.nextChange(time("2026-10-12T18:00:00"),zone));}
 @Test public void timezoneChangesAreEvaluatedFromLocalTime(){long now=time("2026-10-12T10:00:00");assertTrue(WidgetTheme.day(now,zone));assertFalse(WidgetTheme.day(now,ZoneId.of("UTC")));assertEquals(time("2026-10-12T14:00:00"),WidgetTheme.nextChange(now,ZoneId.of("UTC")));}
}
