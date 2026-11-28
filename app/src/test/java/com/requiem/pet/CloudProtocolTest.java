package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;
public class CloudProtocolTest {
    JSONObject example()throws Exception{return new JSONObject(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("../tests/fixtures/desktop-backup-v1.json")),StandardCharsets.UTF_8));}
    JSONObject empty()throws Exception{JSONObject x=example();x.getJSONObject("memory").put("messages",new JSONArray());x.put("device","android-test");return x;}
    @Test public void DesktopSamplePreservesIdentityTimeAndSettingsThroughRoundTrip()throws Exception{
        JSONObject document=CloudProtocol.parse(example().toString().getBytes(StandardCharsets.UTF_8));
        JSONObject merged=CloudProtocol.merge(empty(),document);assertEquals(2,merged.getInt("added"));
        JSONObject restored=merged.getJSONObject("document");JSONArray messages=restored.getJSONObject("memory").getJSONArray("messages");
        assertEquals("user",messages.getJSONObject(0).getString("role"));assertEquals("assistant",messages.getJSONObject(1).getString("role"));
        assertEquals("desktop-example",messages.getJSONObject(0).getString("origin_device"));assertEquals("2026-10-14 18:00:00",messages.getJSONObject(0).getString("time"));
        assertEquals("11111111111111111111111111111111",messages.getJSONObject(0).getString("sync_id"));
        assertEquals(0,CloudProtocol.merge(restored,document).getInt("added"));
        assertEquals(300,CloudProtocol.validate(restored).getJSONObject("settings").getInt("idle_seconds"));
    }
    @Test public void ConflictOrIllegalRoleNeverMutatesLocal()throws Exception{
        JSONObject local=example(),remote=example();String before=local.toString();remote.getJSONObject("memory").getJSONArray("messages").getJSONObject(0).put("content","不同内容");
        try{CloudProtocol.merge(local,remote);fail();}catch(IllegalArgumentException expected){}assertEquals(before,local.toString());
        for(Object value:new Object[]{"system",null,123}){JSONObject x=example();x.getJSONObject("memory").getJSONArray("messages").getJSONObject(0).put("role",value);try{CloudProtocol.validate(x);fail();}catch(Exception expected){}}
    }
    @Test public void SettingsAndSizeLimitsAreStrictAndNoPrivateConfigurationLeaks()throws Exception{
        JSONObject input=example();input.put("api_key","private-secret").put("google_token","private-token").put("screenshot","private-image");input.getJSONObject("settings").put("model_key","private-key");
        String clean=CloudProtocol.validate(input).toString();assertFalse(clean.contains("private-"));
        for(Object value:new Object[]{0,-1,1.5,"300",true}){JSONObject x=example();x.getJSONObject("settings").put("idle_seconds",value);try{CloudProtocol.validate(x);fail();}catch(IllegalArgumentException expected){}}
        JSONObject x=example();x.getJSONObject("settings").put("persona","人".repeat(8001));try{CloudProtocol.validate(x);fail();}catch(IllegalArgumentException expected){}
        try{CloudProtocol.parse(new byte[CloudProtocol.MAX_BYTES+1]);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void SummaryAndPinsMergeWithoutRepeatedGrowthOrSilentTruncation()throws Exception{
        JSONObject a=empty(),b=example();a.getJSONObject("memory").put("summary","本机摘要").put("pins",new JSONArray().put("本机置顶"));b.getJSONObject("memory").put("summary","第一段\n\n第二段").put("pins",new JSONArray().put("电脑置顶"));
        JSONObject merged=CloudProtocol.merge(a,b).getJSONObject("document");assertEquals("本机摘要\n\n第一段\n\n第二段",merged.getJSONObject("memory").getString("summary"));assertEquals(2,merged.getJSONObject("memory").getJSONArray("pins").length());
        assertEquals(merged.getJSONObject("memory").getString("summary"),CloudProtocol.merge(merged,b).getJSONObject("document").getJSONObject("memory").getString("summary"));
        a.getJSONObject("memory").put("summary","a".repeat(11999));try{CloudProtocol.merge(a,b);fail();}catch(IllegalArgumentException expected){}
        JSONArray pins=new JSONArray();for(int i=0;i<30;i++)pins.put("记忆"+i);a=empty();a.getJSONObject("memory").put("pins",pins);try{CloudProtocol.merge(a,b);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void AndroidProactiveMessagesKeepTheirSeparateCategoryAcrossDeviceImport()throws Exception{
        JSONArray rows=example().getJSONObject("memory").getJSONArray("messages");
        JSONObject user=new JSONObject(rows.getJSONObject(0).toString()).put("sync_id","auto-user").put("origin_device","android-first").put("content","[主动陪伴] [新闻简讯] 获取真实新闻");
        JSONObject reply=new JSONObject(rows.getJSONObject(1).toString()).put("sync_id","auto-reply").put("origin_device","android-first");rows.put(user).put(reply);
        java.util.Map<String,String> categories=CloudProtocol.categories(rows);assertEquals("chat",categories.get("11111111111111111111111111111111"));assertEquals("proactive",categories.get("auto-reply"));
    }
    @Test public void MessageCountAndUnicodePinBoundsAreEnforcedBeforeMutation()throws Exception{
        JSONObject x=example();JSONObject row=x.getJSONObject("memory").getJSONArray("messages").getJSONObject(0);JSONArray tooMany=new JSONArray();for(int i=0;i<=100000;i++)tooMany.put(row);x.getJSONObject("memory").put("messages",tooMany);
        try{CloudProtocol.validate(x);fail();}catch(IllegalArgumentException expected){}
        x=example();x.getJSONObject("memory").put("pins",new JSONArray().put("😀".repeat(300)));assertEquals(1,CloudProtocol.validate(x).getJSONObject("memory").getJSONArray("pins").length());
        x.getJSONObject("memory").put("pins",new JSONArray().put("😀".repeat(301)));try{CloudProtocol.validate(x);fail();}catch(IllegalArgumentException expected){}
        assertTrue(CloudProtocol.id().matches("[0-9a-f]{32}"));assertNotEquals(CloudProtocol.id(),CloudProtocol.id());
    }
    @Test public void WrongTypesTimeZoneAndNestedPayloadFailClosed()throws Exception{
        JSONObject x=example();x.put("created_at","2026-10-14T10:00:00");try{CloudProtocol.validate(x);fail();}catch(IllegalArgumentException expected){}
        x=example();x.getJSONObject("memory").getJSONArray("messages").getJSONObject(0).put("time","2026-02-31 12:00:00");try{CloudProtocol.validate(x);fail();}catch(IllegalArgumentException expected){}
        try{CloudProtocol.parse(("[".repeat(40)+"0"+"]".repeat(40)).getBytes(StandardCharsets.UTF_8));fail();}catch(IllegalArgumentException expected){}
    }
}
