package com.requiem.pet;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class MemoryAutomationCompatibilityTest {
    private AiTurn fact(String text,String evidence,String id)throws Exception{
        return AiTurn.parse(JsonData.object("reply","已记住","memories",new JSONArray().put(
            JsonData.object("id",id,"text",text,"category","preference","evidence",evidence))).toString(),true);
    }
    @Test public void legacyMemoryAndDocumentSurviveRoundTrip(){
        String legacy=JsonData.object("enabled",true,"automatic",true,"document","我的长期记忆文档",
            "items",new JSONArray().put(JsonData.object("id","old","text","喜欢猫","category","preference","source","manual","updatedAt",1000))).toString();
        MemoryBook b=new MemoryBook(legacy),copy=new MemoryBook(b.serialize());
        assertEquals("我的长期记忆文档",copy.snapshot().optString("document"));
        assertEquals("喜欢猫",copy.snapshot().optJSONArray("items").optJSONObject(0).optString("text"));
        assertEquals("preference",copy.snapshot().optJSONArray("items").optJSONObject(0).optString("memoryKind"));
    }
    @Test public void conflictKeepsHistoryAndLatestValue(){
        MemoryBook b=new MemoryBook("{}");
        String id=b.save("","喜欢猫","preference","manual",1000);
        b.save(id,"喜欢鸟","preference","manual",2000);
        JSONObject row=b.snapshot().optJSONArray("items").optJSONObject(0);
        assertEquals("喜欢鸟",row.optString("text"));
        assertEquals("喜欢猫",row.optJSONArray("versions").optJSONObject(0).optString("text"));
        assertEquals(1000,row.optLong("createdAt"));assertEquals(2000,row.optLong("eventAt"));
        assertTrue(b.context("以前的偏好").contains("喜欢猫"));
    }
    @Test public void deletedFactsCannotBeRelearnedFromOldOrNewSummary()throws Exception{
        MemoryBook b=new MemoryBook("{}");
        String id=b.save("","喜欢猫","preference","manual",1000);b.delete(id);
        b=new MemoryBook(b.serialize());
        b.learn(fact("喜欢猫","喜欢猫",""),"我喜欢猫",b.revision(),2000);
        b.learn(fact("喜欢猫","喜欢猫",""),"我喜欢猫",b.revision(),System.currentTimeMillis()+10000);
        assertEquals(0,b.snapshot().optJSONArray("items").length());
    }
    @Test public void deletedOldFactsCannotReturnAsParaphrases()throws Exception{
        MemoryBook b=new MemoryBook("{}");String id=b.save("","喜欢猫","preference","manual",1000);b.delete(id);
        b.learn(fact("用户爱猫","爱猫",""),"我爱猫",b.revision(),2000);
        assertEquals(0,b.snapshot().optJSONArray("items").length());
    }
    @Test public void hypotheticalStatementIsNeverLearnedAsUserFact()throws Exception{
        MemoryBook b=new MemoryBook("{}");
        b.learn(fact("喜欢猫","喜欢猫",""),"假如我喜欢猫，会怎么样",b.revision(),1000);
        assertEquals(0,b.snapshot().optJSONArray("items").length());
    }
    @Test public void expiredPublicMemoryHasLastVerificationAndPendingState(){
        MemoryBook b=new MemoryBook("{}");
        b.save("","软件版本是1.0","other","chat",1000);
        String context=b.context("软件版本");
        assertTrue(context.contains("pending"));assertTrue(context.contains("lastVerifiedAt"));
    }
    @Test public void duplicateWriteKeepsRevisionAndVersionCountStable(){
        MemoryBook b=new MemoryBook("{}");String id=b.save("","喜欢猫","preference","manual",1000);
        long rev=b.revision();b.save(id,"喜欢猫","preference","chat",2000);
        assertEquals(rev,b.revision());assertEquals("manual",b.snapshot().optJSONArray("items").optJSONObject(0).optString("source"));
    }
}
