package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PersonaBookTest {
    private final long now=100000;
    private PersonaBook book(){return new PersonaBook("{}","现有人设作为基础",now);}
    private JSONArray sources(){return new JSONArray().put(JsonData.object("kind","chat","id","user-1","text","以后回答简短一些，语气可以更自然")); }
    private JSONObject response(String section,String value){
        return JsonData.object("changed",true,"reason","用户明确希望回答简短自然",
            "updates",new JSONArray().put(JsonData.object("section",section,"value",value,"basis",
                new JSONArray().put(JsonData.object("kind","chat","id","user-1","quote","回答简短一些")))));
    }
    @Test public void keepsOriginalPersonaAndDefaultsToHourlyAssessment(){
        PersonaBook b=book();assertEquals("现有人设作为基础",b.effective());
        assertTrue(b.enabled());assertEquals(1,b.interval());assertEquals(1,b.root.optJSONArray("versions").length());
        assertEquals(now+3600000,b.root.optLong("nextAt"));
    }
    @Test public void migrationRunsOnlyOnceAndRoundTripKeepsCursor(){
        PersonaBook b=book();b.initializeCursor(1000);assertEquals(940,b.root.optLong("cursor"));
        b=new PersonaBook(b.serialize(),"不应覆盖的默认值",now+1);b.initializeCursor(5000);
        assertEquals(940,b.root.optLong("cursor"));assertEquals("现有人设作为基础",b.effective());
    }
    @Test public void noNewConversationOrMemorySkipsCalls(){
        PersonaBook b=book();b.finish(12,3,"无需调整","unchanged",now);
        assertFalse(b.due(now+7200000,12,3,false));
        assertTrue(b.due(now+7200000,13,3,false));
        assertTrue(b.due(now+7200000,12,4,false));
    }
    @Test public void optionalObservationsPermitHourlyReassessment(){
        PersonaBook b=book();b.finish(12,3,"完成","unchanged",now);
        PersonaBook.put(b.root,"useUsage",true);
        assertTrue(b.due(now+7200000,12,3,false));
    }
    @Test public void changesAreEvidenceAnchoredAndImmediatelyEffective(){
        PersonaBook b=book();
        assertTrue(b.apply(response("style","整体回复简洁自然"),sources(),20,7,now+4000000));
        assertTrue(b.effective().contains("整体回复简洁自然"));
        assertEquals(20,b.root.optLong("cursor"));assertEquals(7,b.root.optLong("memoryRevision"));
        assertEquals(2,b.root.optJSONArray("versions").length());
        JSONObject change=b.root.optJSONArray("versions").optJSONObject(1).optJSONArray("changes").optJSONObject(0);
        assertEquals("",change.optString("before"));assertEquals("整体回复简洁自然",change.optString("after"));
    }
    @Test public void allSectionsIncludingBaseMayBeAdjusted(){
        for(String section:PersonaBook.KEYS){
            PersonaBook b=book();assertTrue(b.apply(response(section,"自然且有主见"),sources(),1,1,now));
            assertEquals("自然且有主见",b.sections().optString(section));
        }
    }
    @Test public void invalidEvidenceCannotPartiallyWriteChanges(){
        PersonaBook b=book();String before=b.serialize();
        JSONObject candidate=response("tone","自然一些");
        PersonaBook.put(candidate.optJSONArray("updates").optJSONObject(0),"basis",new JSONArray().put(
            JsonData.object("kind","chat","id","missing","quote","回答简短一些")));
        try{b.apply(candidate,sources(),20,1,now);fail();}catch(IllegalArgumentException expected){}
        assertEquals(before,b.serialize());
    }
    @Test public void assistantStatementsCannotBecomeEvidence(){
        PersonaBook b=book();JSONObject candidate=response("style","自称用户是程序员");
        try{b.apply(candidate,new JSONArray(),20,1,now);fail();}catch(IllegalArgumentException expected){}
        assertEquals(1,b.root.optJSONArray("versions").length());
    }
    @Test public void noChangeAdvancesCursorWithoutAddingVersions(){
        PersonaBook b=book();b.apply(JsonData.object("changed",false,"updates",new JSONArray()),sources(),50,4,now);
        assertEquals(50,b.root.optLong("cursor"));assertEquals(1,b.root.optJSONArray("versions").length());
    }
    @Test public void keepsTwentyVersionsIncludingOriginalAndRestoresByAddingNewVersion(){
        PersonaBook b=book();
        for(int i=0;i<30;i++)b.manual(JsonData.object("tone","语气版本"+i),"用户修改",now+i);
        JSONArray versions=b.root.optJSONArray("versions");
        assertEquals(20,versions.length());assertEquals(1,versions.optJSONObject(0).optLong("version"));
        long previous=b.revision();b.restore(1,now+100);
        assertEquals("现有人设作为基础",b.effective());assertTrue(b.revision()>previous);
        assertEquals("restore",b.root.optJSONArray("versions").optJSONObject(19).optString("source"));
    }
    @Test public void restoresAllSectionsAndKeepsAssessmentCursor(){
        PersonaBook b=book();b.manual(JsonData.object("tone","轻松"),"修改",now);
        long version=b.revision();b.finish(80,3,"完成","unchanged",now);
        b.manual(JsonData.object("tone","严肃","style","详细"),"修改",now+1);
        b.restore(version,now+2);
        assertEquals("轻松",b.sections().optString("tone"));assertEquals("",b.sections().optString("style"));
        assertEquals(80,b.root.optLong("cursor"));
    }
    @Test public void failurePreservesPersonaAndCursorAndBacksOff(){
        PersonaBook b=book();b.finish(15,3,"完成","unchanged",now);
        String persona=b.effective();b.failure("网络失败",now+1);
        assertEquals(persona,b.effective());assertEquals(15,b.root.optLong("cursor"));
        assertEquals(now+1+5*60000,b.root.optLong("nextAt"));
        assertEquals(1,b.root.optJSONArray("versions").length());
    }
    @Test public void rejectsUnknownSectionsAndOversizedOrBlankBase(){
        PersonaBook b=book();
        try{b.apply(response("permissions","任意授权"),sources(),1,1,now);fail();}catch(IllegalArgumentException expected){}
        try{b.manual(JsonData.object("base",""),"清空",now);fail();}catch(IllegalArgumentException expected){}
        try{b.manual(JsonData.object("style","文".repeat(8001)),"过长",now);fail();}catch(IllegalArgumentException expected){}
        assertEquals("现有人设作为基础",b.effective());
    }
    @Test public void disabledAssessmentNeverRunsEvenWhenForced(){
        PersonaBook b=book();b.configure(false,1,now);
        assertFalse(b.due(now+9999999,20,1,true));
    }
    @Test public void fullTextSnapshotIncludesAllPreviouslySavedSections(){
        PersonaBook b=book();b.manual(JsonData.object("tone","轻松自然","style","简洁有主见"),"编辑",now);
        String text=b.snapshot().optString("text");
        assertTrue(text.contains("现有人设作为基础"));assertTrue(text.contains("轻松自然"));assertTrue(text.contains("简洁有主见"));
        long revision=b.revision();int versions=b.root.optJSONArray("versions").length();
        b.replaceText(text,"保存同一完整人设",now+1);
        assertEquals(revision,b.revision());assertEquals(versions,b.root.optJSONArray("versions").length());
    }
    @Test public void editingFullTextKeepsVersionHistoryAndFutureAutomaticGrowth(){
        PersonaBook b=book();b.manual(JsonData.object("tone","轻松"),"编辑",now);
        b.replaceText("完整的新角色设定","编辑完整人设",now+1);
        assertEquals("完整的新角色设定",b.effective());assertEquals("",b.sections().optString("tone"));
        assertEquals(3,b.root.optJSONArray("versions").length());
        b.apply(response("style","整体回复简洁自然"),sources(),10,1,now+2);
        assertTrue(b.effective().contains("完整的新角色设定"));assertTrue(b.effective().contains("整体回复简洁自然"));
    }
    @Test public void unchangedAssessmentKeepsSpecificReasonWithoutCreatingVersion(){
        PersonaBook b=book();
        b.apply(JsonData.object("changed",false,"reason","声音约定中已记录小雅，无需重复添加","updates",new JSONArray()),sources(),7,2,now);
        assertEquals("声音约定中已记录小雅，无需重复添加",b.root.optString("status"));
        assertEquals(1,b.root.optJSONArray("versions").length());
    }
    @Test public void voiceAgreementUsesUserEvidenceAndSurvivesOlderVersions(){
        PersonaBook b=book();
        JSONArray evidence=new JSONArray().put(JsonData.object("kind","chat","id","voice-1","text","请记住，你的朗读音色叫小雅"));
        JSONObject patch=JsonData.object("changed",true,"reason","用户明确指定声音名称","updates",new JSONArray().put(
            JsonData.object("section","voice","value","朗读音色名称：小雅","basis",new JSONArray().put(JsonData.object("kind","chat","id","voice-1","quote","你的朗读音色叫小雅")))));
        assertTrue(b.apply(patch,evidence,1,1,now));
        assertTrue(new PersonaBook(b.serialize(),"旧基础",now).effective().contains("朗读音色名称：小雅"));
        b.restore(1,now+1);assertEquals("",b.sections().optString("voice"));
    }
    @Test public void sourceSelectionDoesNotDropEarlierExplicitAgreementWithinBatch(){
        JSONArray batch=new JSONArray();
        batch.put(JsonData.object("role","user","category","chat","message_id","voice-1","content","记住你的声音叫小雅"));
        for(int i=0;i<30;i++)batch.put(JsonData.object("role","assistant","category","chat","content","普通回复"));
        JSONArray result=PersonaBook.sources(new MemoryBook("{}"),batch);
        assertEquals(1,result.length());assertEquals("voice-1",result.optJSONObject(0).optString("id"));
    }
    @Test public void manualReviewKeepsNewestMessagesWithinInputBudget()throws Exception{
        JSONArray raw=new JSONArray();
        for(int i=1;i<=60;i++)raw.put(JsonData.object("id",i,"role","user","category","chat","content",i==60?"你的声音名称是小雅":"普通内容".repeat(300)));
        JSONArray batch=PersonaBook.prepare(raw,true);
        assertTrue(batch.length()<60);assertEquals(60,batch.optJSONObject(batch.length()-1).optLong("local_id"));
        assertEquals("你的声音名称是小雅",batch.optJSONObject(batch.length()-1).optString("content"));
        assertTrue(PersonaBook.sources(new MemoryBook("{}"),batch).toString().contains("你的声音名称是小雅"));
    }
    @Test public void defaultPersonaIsDistributedAndEveryOriginalSentenceSurvives(){
        PersonaBook b=new PersonaBook("{}",AiProtocol.DEFAULT_PERSONA,now);
        int nonempty=0;for(String key:PersonaBook.KEYS)if(!b.sections().optString(key).isBlank())nonempty++;
        assertTrue(nonempty>=4);assertTrue(b.sections().optString("base").startsWith("你是用户的手机桌宠"));
        for(String sentence:AiProtocol.DEFAULT_PERSONA.split("(?<=[。！？；\n])",-1))
            if(!sentence.isBlank())assertTrue(sentence,b.effective().contains(sentence.trim()));
        assertEquals(AiProtocol.DEFAULT_PERSONA,b.root.optJSONArray("versions").optJSONObject(0).optJSONObject("sections").optString("base"));
        long revision=b.revision();b.organize(now+1);assertEquals(revision,b.revision());
    }
    @Test public void legacyLayoutMigrationKeepsExistingOverridesAndRunsOnlyOnce(){
        PersonaBook old=book();String original="你是小雅。称呼用户为阿明。回复尽量简短。性格开朗。朗读音色叫小雅！！";
        old.manual(JsonData.object("base",original,"voice","最新音色名称是晓晓"),"旧设定",now);
        old.root.remove("layoutVersion");
        PersonaBook migrated=new PersonaBook(old.serialize(),"不可覆盖",now+1);
        assertEquals("你是小雅。",migrated.sections().optString("base"));
        assertTrue(migrated.sections().optString("address").contains("称呼用户为阿明。"));
        assertTrue(migrated.sections().optString("style").contains("回复尽量简短。"));
        assertTrue(migrated.sections().optString("voice").endsWith("最新音色名称是晓晓"));
        long revision=migrated.revision();
        assertEquals(revision,new PersonaBook(migrated.serialize(),"不可覆盖",now+2).revision());
        migrated.restore(old.revision(),now+3);assertEquals(original,migrated.sections().optString("base"));
    }
}
