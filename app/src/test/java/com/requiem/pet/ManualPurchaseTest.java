package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class ManualPurchaseTest {
    JSONObject chosen(){return JsonData.object("status","user_confirmed","merchant","山间咖啡","products",new JSONArray().put("冰美式"));}
    @Test public void explicitCurrentPagePurchaseCommandsAreDistinctFromQuestionsAndBrowsing(){
        for(String text:new String[]{"记录当前页购买的东西","请帮我记录一下当前页面买的商品。","记住这页我刚才买的东西","帮我记一下当前页已经买的商品到长期记忆"}){assertTrue(text,ManualPurchase.matches(text));assertFalse(TaskCommand.matches(text));assertEquals(LocalCommand.Kind.CHAT,LocalCommand.classify(text));}
        for(String text:new String[]{"记录当前页想买的东西","记录我的笔记","能不能记录当前页购买的东西？","我没有买当前页的东西","记录以前买的东西"})assertFalse(text,ManualPurchase.matches(text));
    }
    @Test public void manualConfirmationDoesNotNeedPaymentEvidenceButStillNeedsSafeNames()throws Exception{
        assertNotNull(ManualPurchase.parse(chosen()));assertNull(ManualPurchase.parse(chosen().put("merchant","")));assertNull(ManualPurchase.parse(chosen().put("products",new JSONArray())));
        assertNull(ManualPurchase.parse(chosen().put("status","payment_success")));assertNull(ManualPurchase.parse(chosen().put("address","private")));assertNull(ManualPurchase.parse(chosen().put("products",new JSONArray().put("订单号123456789"))));
    }
    @Test public void explicitUserSaveWorksWithoutAutomaticLearningAndRetainsDeduplication(){
        MemoryBook memory=new MemoryBook("{}");memory.configure(true,false);PurchaseBook book=new PurchaseBook("{}");PurchaseObservation item=ManualPurchase.parse(chosen());
        assertEquals(0,book.observe(item,memory,memory.revision(),1791878400000L));
        assertEquals(1,book.confirmedByUser(item,memory,memory.revision(),1791878400000L));
        assertEquals(0,book.confirmedByUser(item,memory,memory.revision(),1791878401000L));
        assertEquals(1,memory.snapshot().optJSONArray("items").length());assertFalse(book.serialize().contains("payment_success"));
    }
    @Test public void editsOrFullMemoryStillBlockUnintendedWrites(){
        MemoryBook memory=new MemoryBook("{}");PurchaseBook book=new PurchaseBook("{}");long old=memory.revision();memory.configure(true,true);
        assertEquals(0,book.confirmedByUser(ManualPurchase.parse(chosen()),memory,old,1791878400000L));
        for(int i=0;i<MemoryBook.LIMIT;i++)memory.save("","已有记忆"+i,"other","manual",1791878400000L);
        assertEquals(0,book.confirmedByUser(ManualPurchase.parse(chosen()),memory,memory.revision(),1791878400000L));assertEquals(MemoryBook.LIMIT,memory.snapshot().optJSONArray("items").length());
    }
}
