package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class MemoryCorrectionTest {
    private JSONObject change(String id,String before,String evidence,String action,String text){return JsonData.object("id",id,"before",before,"evidence",evidence,"action",action,"text",text,"category","preference");}
    private AiTurn turn(JSONObject... changes)throws Exception{JSONArray array=new JSONArray();for(JSONObject change:changes)array.put(change);return AiTurn.parse(JsonData.object("reply","模型声称保存了","corrections",array).toString(),true);}
    @Test public void preferenceCorrectionReplacesSameIdAndSurvivesReload()throws Exception{
        MemoryBook book=new MemoryBook("{}");String id=book.save("","用户喜欢咖啡","preference","manual",1),user="我现在不喜欢咖啡了";
        String receipt=book.correct(turn(change(id,"用户喜欢咖啡",user,"replace","用户现在不喜欢咖啡")),user,book.revision(),2);
        MemoryBook loaded=new MemoryBook(book.serialize());assertEquals(1,loaded.available().length());assertEquals(id,loaded.available().getJSONObject(0).getString("id"));assertTrue(receipt.contains("→"));assertFalse(loaded.context().contains("\"text\":\"用户喜欢咖啡\""));assertTrue(loaded.context().contains("不喜欢咖啡"));
    }
    @Test public void userCanCorrectWithAutomaticLearningOffButCannotWithMemoryDisabled()throws Exception{
        MemoryBook book=new MemoryBook("{}");String id=book.save("","用户喜欢咖啡","preference","manual",1);book.configure(true,false);String user="我现在不喜欢咖啡了";
        AiTurn correction=turn(change(id,"用户喜欢咖啡",user,"replace","用户不喜欢咖啡"));
        assertTrue(book.correct(correction,user,book.revision(),2).startsWith("已更新"));
        book.configure(false,false);String before=book.serialize();assertTrue(book.correct(correction,user,book.revision(),3).contains("已关闭"));assertEquals(before,book.serialize());
    }
    @Test public void ambiguousPurchaseReferenceCannotDeleteWrongOrder()throws Exception{
        MemoryBook book=new MemoryBook("{}");String first=book.save("","已购买：店家「甲店」；商品「咖啡」","other","purchase",1);book.save("","已购买：店家「乙店」；商品「牛奶」","other","purchase",1);
        String before=book.serialize(),user="这个不是我买的";
        assertTrue(book.correct(turn(change(first,"已购买：店家「甲店」；商品「咖啡」",user,"delete","")),user,book.revision(),2).startsWith("本次未修改"));assertEquals(before,book.serialize());
        user="甲店咖啡不是我买的";assertTrue(book.correct(turn(change(first,"已购买：店家「甲店」；商品「咖啡」",user,"delete","")),user,book.revision(),3).startsWith("已更新"));assertEquals(1,book.available().length());assertTrue(book.context().contains("牛奶"));
    }
    @Test public void sameProductAcrossTwoShopsNeedsTheShopOrExplicitPlural()throws Exception{
        MemoryBook book=new MemoryBook("{}");String before="已购买：店家「甲店」；商品「咖啡」",id=book.save("",before,"other","purchase",1);book.save("","已购买：店家「乙店」；商品「咖啡」","other","purchase",1);
        String original=book.serialize(),user="咖啡不是我买的";
        book.correct(turn(change(id,before,user,"delete","")),user,book.revision(),2);assertEquals(original,book.serialize());
        user="甲店咖啡不是我买的";assertTrue(book.correct(turn(change(id,before,user,"delete","")),user,book.revision(),3).startsWith("已更新"));assertEquals(1,book.available().length());
    }
    @Test public void staleRevisionWrongOldTextOrUnrelatedTargetLeavesEverythingUntouched()throws Exception{
        MemoryBook book=new MemoryBook("{}");String id=book.save("","用户喜欢咖啡","preference","manual",1),user="我现在不喜欢咖啡了";String original=book.serialize();
        book.correct(turn(change(id,"用户喜欢咖啡",user,"replace","用户不喜欢咖啡")),user,book.revision()-1,2);assertEquals(original,book.serialize());
        book.correct(turn(change(id,"错误旧内容",user,"replace","用户不喜欢咖啡")),user,book.revision(),2);assertEquals(original,book.serialize());
        user="更正：我不喜欢牛奶了";book.correct(turn(change(id,"用户喜欢咖啡",user,"replace","用户不喜欢牛奶")),user,book.revision(),2);assertEquals(original,book.serialize());
        // Multiple candidate preferences force lexical identification instead of a guessed reference.
        book.save("","用户喜欢红茶","preference","manual",2);original=book.serialize();user="这个不是我买的";
        book.correct(turn(change(id,"用户喜欢咖啡",user,"delete","")),user,book.revision(),3);assertEquals(original,book.serialize());
    }
    @Test public void invalidSecondChangeRollsBackEntireBatch()throws Exception{
        MemoryBook book=new MemoryBook("{}");String id=book.save("","用户喜欢咖啡","preference","manual",1),user="更正：我现在不喜欢咖啡了";String original=book.serialize();
        book.correct(turn(change(id,"用户喜欢咖啡",user,"replace","用户不喜欢咖啡"),change("missing","旧内容",user,"delete","")),user,book.revision(),2);assertEquals(original,book.serialize());
    }
    @Test public void exactDuplicateCorrectionKeepsOneFactWithoutOldContradiction()throws Exception{
        MemoryBook book=new MemoryBook("{}");String id=book.save("","用户喜欢咖啡","preference","manual",1);book.save("","用户不喜欢咖啡","preference","manual",1);String user="我现在不喜欢咖啡了";
        book.correct(turn(change(id,"用户喜欢咖啡",user,"replace","用户不喜欢咖啡")),user,book.revision(),2);assertEquals(1,book.available().length());assertEquals(id,book.available().getJSONObject(0).getString("id"));
    }
    @Test public void explicitMergeDoesNotLoseKeptFactDuringTransientDuplicate()throws Exception{
        MemoryBook book=new MemoryBook("{}");String a=book.save("","用户喜欢咖啡","preference","manual",1),b=book.save("","用户爱喝咖啡","preference","manual",1),user="把咖啡的两条重复记忆合并，改成用户爱喝咖啡";
        assertTrue(book.correct(turn(change(a,"用户喜欢咖啡",user,"replace","用户爱喝咖啡"),change(b,"用户爱喝咖啡",user,"delete","")),user,book.revision(),2).startsWith("已更新"));assertEquals(1,book.available().length());assertEquals(a,book.available().getJSONObject(0).getString("id"));
    }
    @Test public void examplesQuestionsNegationAndUnanchoredEvidenceCannotEditMemory()throws Exception{
        for(String text:new String[]{"假如我现在不喜欢咖啡了","我现在不喜欢咖啡了吗？","不要修改我喜欢咖啡的记忆","别人说我现在不喜欢咖啡了","我忘记带钥匙了","把文字改成红色","把闹钟改成两分钟","以前住这里现在搬家了","帮我纠正这句英语"})assertFalse(text,MemoryCorrectionPolicy.requested(text));
        MemoryBook book=new MemoryBook("{}");String id=book.save("","用户喜欢咖啡","preference","manual",1),user="更正咖啡的记忆";String original=book.serialize();
        book.correct(turn(change(id,"用户喜欢咖啡","我现在不喜欢咖啡了","replace","用户不喜欢咖啡")),user,book.revision(),2);assertEquals(original,book.serialize());
    }
}
