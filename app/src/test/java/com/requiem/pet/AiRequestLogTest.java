package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class AiRequestLogTest {
    @Test public void SourcesRemainSeparateAndHistoryStaysBounded()throws Exception{
        AiRequestLog log=new AiRequestLog("[]");
        long news=log.begin("自动新闻总结","日常接口","daily-model",1000);
        log.finish(news,2300,true);
        long watch=log.begin("一起看评价","一起看接口","watch-model",2000);
        log.finish(watch,1500,false);
        JSONArray items=log.snapshot();assertEquals("自动新闻总结",items.getJSONObject(0).getString("source"));
        assertEquals(2300,items.getJSONObject(0).getLong("elapsedMs"));assertEquals("失败或取消",items.getJSONObject(1).getString("status"));
        for(int i=0;i<30;i++)log.begin("手动文字聊天","日常接口","model",3000+i);
        assertEquals(20,log.snapshot().length());
        AiRequestLog restored=new AiRequestLog(log.serialize());assertEquals("上次运行未完成",restored.snapshot().getJSONObject(0).getString("status"));
    }
    @Test public void RestoringWhitelistsMetadataAndSnapshotCannotAlterStoredRecords()throws Exception{
        AiRequestLog log=new AiRequestLog("[{\"source\":\"新闻摘要重试\",\"profile\":\"日常接口\",\"model\":\"m\",\"prompt\":\"private\",\"key\":\"private\",\"image\":\"private\"}]");
        assertFalse(log.serialize().contains("private"));assertFalse(log.serialize().contains("prompt"));
        log.snapshot().getJSONObject(0).put("source","changed");assertEquals("新闻摘要重试",log.snapshot().getJSONObject(0).getString("source"));
    }
}
