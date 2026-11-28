package com.requiem.pet;
import java.time.*;
final class WidgetTheme {
 static boolean day(long now,ZoneId zone){int hour=Instant.ofEpochMilli(now).atZone(zone).getHour();return hour>=6&&hour<18;}
 static long nextChange(long now,ZoneId zone){ZonedDateTime local=Instant.ofEpochMilli(now).atZone(zone);LocalDate date=local.toLocalDate();int hour=local.getHour();LocalTime next=LocalTime.of(hour<6?6:hour<18?18:6,0);if(hour>=18)date=date.plusDays(1);return date.atTime(next).atZone(zone).toInstant().toEpochMilli();}
}
