package com.requiem.pet;
import java.time.*;import java.time.format.DateTimeFormatter;import java.util.Locale;
final class ChatTimestamp {
 private static final DateTimeFormatter FORMAT=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm",Locale.ROOT);
 static String format(long time,ZoneId zone){if(time<=0)return "时间未记录";try{return FORMAT.format(Instant.ofEpochMilli(time).atZone(zone));}catch(DateTimeException invalid){return "时间未记录";}}
}
