package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class LifeFlowTest {
 @Test public void mockVisualSummaryBecomesARealTextNoteCompatibleWithCloudWhitelist()throws Exception{
  AiHttpClient client=new AiHttpClient((endpoint,key,body)->{String system=body.optJSONArray("messages").optJSONObject(0).optString("content");assertTrue(system.contains("不推断购买成功"));assertTrue(body.toString().contains("image_url"));return "玻璃杯\n透明玻璃杯，页面标价29元。容量未能确认。";});
  JSONObject request=AiProtocol.request("deepseek-flash",LifeMemory.instructions(),new JSONArray(),"帮我记一下这个","localScreenshot",false);
  String summary=client.send("https://api.example.test","fake-test-key",request);TaskBook book=new TaskBook("[]","android-test");JSONObject row=book.add(new TaskCommand(summary,0,"note","随手记"),1800000000000L);book.folder(row.getString("id"),"随手记");row.put("deleted",false).put("localScreenshot",true);
  JSONObject clean=NoteProtocol.note(row);JSONObject exported=NoteProtocol.document(new JSONArray().put(clean));assertEquals(summary,exported.getJSONArray("notes").getJSONObject(0).getString("text"));assertFalse(exported.toString().contains("localScreenshot"));assertFalse(exported.toString().contains("fake-test-key"));assertFalse(exported.toString().contains("localScreenshot"));assertEquals("随手记",clean.getString("folder"));
 }
 @Test public void localNoteCapacityFailureDoesNotChangeSavedBook(){TaskBook book=new TaskBook("[]");for(int i=0;i<500;i++)book.add(new TaskCommand("笔记"+i,0,"note",""),1800000000000L+i);String before=book.encoded();try{book.add(new TaskCommand("待存截图的摘要",0,"note","随手记"),1800000001000L);fail();}catch(IllegalArgumentException expected){}assertEquals(before,book.encoded());}
}
