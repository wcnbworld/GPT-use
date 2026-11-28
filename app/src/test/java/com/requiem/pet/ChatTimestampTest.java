package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;import java.time.*;
public class ChatTimestampTest {
 private long stamp(String s){return Instant.parse(s).toEpochMilli();}
 @Test public void displaysDateAndMinuteInLocalZone(){assertEquals("2026-11-16 10:05",ChatTimestamp.format(stamp("2026-11-16T02:05:00Z"),ZoneId.of("Asia/Shanghai")));}
 @Test public void midnightAndYearBoundaryAreUnambiguous(){assertEquals("2027-01-01 00:01",ChatTimestamp.format(stamp("2026-12-31T16:01:00Z"),ZoneId.of("Asia/Singapore")));}
 @Test public void oldYearsKeepTheirYear(){assertEquals("2025-01-03 04:05",ChatTimestamp.format(stamp("2025-01-03T04:05:00Z"),ZoneOffset.UTC));}
 @Test public void doesNotInventMissingTime(){for(long n:new long[]{0,-1})assertEquals("时间未记录",ChatTimestamp.format(n,ZoneOffset.UTC));}
 @Test public void timezoneChangesReformatSameInstant(){long t=stamp("2026-11-16T02:05:00Z");assertEquals("2026-11-16 02:05",ChatTimestamp.format(t,ZoneOffset.UTC));assertEquals("2026-11-15 18:05",ChatTimestamp.format(t,ZoneId.of("America/Los_Angeles")));}
 @Test public void dstUsesOffsetAtMessageTime(){assertEquals("2026-07-01 05:00",ChatTimestamp.format(stamp("2026-07-01T12:00:00Z"),ZoneId.of("America/Los_Angeles")));}
}
