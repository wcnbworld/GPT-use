package com.requiem.pet;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
public class DeviceInfoTest {
    @Test public void versionUsesSuppliedInstalledMetadataNotHardcodedRelease(){
        String text=DeviceInfo.answer(JsonData.object("app_version","9.8.7-test","app_build",987),DeviceInfoQuery.Kind.APP);
        assertTrue(text.contains("9.8.7-test"));assertTrue(text.contains("987"));
    }
    @Test public void unknownBatteryIsNeverReportedAsZeroOrCharging(){
        String text=DeviceInfo.answer(new JSONObject(),DeviceInfoQuery.Kind.BATTERY);
        assertTrue(text.contains("暂时无法读取"));assertTrue(text.contains("充电状态未知"));assertFalse(text.contains("0%"));
    }
    @Test public void memoryAndStorageAreDifferentFacts(){
        JSONObject d=JsonData.object("ram_total_bytes",8L*1073741824,"ram_available_bytes",2L*1073741824,"data_storage_total_bytes",128L*1073741824,"data_storage_available_bytes",32L*1073741824);
        assertTrue(DeviceInfo.answer(d,DeviceInfoQuery.Kind.MEMORY).contains("8.0 GiB"));
        assertTrue(DeviceInfo.answer(d,DeviceInfoQuery.Kind.STORAGE).contains("32.0 GiB"));
        assertFalse(DeviceInfo.answer(d,DeviceInfoQuery.Kind.MEMORY).contains("128.0"));
    }
    @Test public void fullOverviewContainsOnlyWhitelistedFacts(){
        JSONObject d=JsonData.object("app_version","1.0","brand","Example","model","Phone","android","14","battery_percent",37,"charging",false,"api_key","must-not-appear","notification","private","serial","private-id");
        String text=DeviceInfo.answer(d,DeviceInfoQuery.Kind.ALL);
        assertTrue(text.contains("37%"));assertFalse(text.contains("must-not-appear"));assertFalse(text.contains("private"));
    }
    @Test public void modelContextCarriesLiveDateAndBatteryWithNoClaimToCalendarEvents()throws Exception{
        JSONObject data=new JSONObject().put("local_time","2026-10-17 14:30:00 星期六").put("timezone","Asia/Shanghai").put("battery_percent",64).put("charging",false);
        String context=DeviceInfo.context(data);
        assertTrue(context.contains("2026-10-17"));assertTrue(context.contains("星期六"));assertTrue(context.contains("battery_percent"));assertTrue(context.contains("64"));
        assertTrue(context.contains("不代表读取了日历应用中的私人日程"));
        assertTrue(DeviceInfo.answer(data,DeviceInfoQuery.Kind.BATTERY).contains("64%"));
    }
    @Test public void combinedLocalFactsRetainKnownDataWhenAnotherFieldIsMissing(){
        String reply=DeviceInfo.answer(JsonData.object("battery_percent",61,"charging",false),java.util.Arrays.asList(DeviceInfoQuery.Kind.BATTERY,DeviceInfoQuery.Kind.DEVICE));
        assertTrue(reply.contains("61%"));assertTrue(reply.contains("暂时无法读取"));
        assertFalse(reply.contains("屏幕分辨率"));assertFalse(reply.contains("0%"));
    }
}
