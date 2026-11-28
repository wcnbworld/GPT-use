package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;

public class PurchaseBookTest {
    private JSONObject confirmed(){return JsonData.object("confirmed",true,"current",true,"status","payment_success","evidence","支付成功","merchant","山间咖啡","products",new JSONArray().put("冰美式"));}
    private PurchaseObservation paid(){return PurchaseObservation.parse(confirmed());}
    private static final long NOW=1791878400000L;
    @Test public void OnlyExplicitCurrentSuccessWithVisibleMerchantAndProductsIsAccepted()throws Exception{
        assertNotNull(paid());
        for(String quote:new String[]{"待付款","下单成功","付款中","购物车","历史订单","已完成"})assertNull(PurchaseObservation.parse(confirmed().put("evidence",quote)));
        assertNull(PurchaseObservation.parse(confirmed().put("current",false)));
        assertNull(PurchaseObservation.parse(confirmed().put("confirmed","true")));
        assertNull(PurchaseObservation.parse(confirmed().put("merchant","")));
        assertNull(PurchaseObservation.parse(confirmed().put("products",new JSONArray())));
        assertNull(PurchaseObservation.parse(confirmed().put("status","pending")));
    }
    @Test public void PrivateFieldsOrPrivateStringsFailClosed()throws Exception{
        for(String field:new String[]{"address","orderId","amount","paymentMethod","phone"})assertNull(PurchaseObservation.parse(confirmed().put(field,"private")));
        for(String secret:new String[]{"订单号123456789","上海市人民路88号","收货人小明","付款金额23元","188 8888 8888","１８８８８８８８８８８","phone:18888888888","https://receipt.test/123"})assertNull(secret,PurchaseObservation.parse(confirmed().put("products",new JSONArray().put(secret))));
        assertNotNull(PurchaseObservation.parse(confirmed().put("merchant","苹果官方店").put("products",new JSONArray().put("iPhone 16 Pro"))));
    }
    @Test public void SuccessEnvelopePreservesSilentReplyButOnlySafePurchaseFields()throws Exception{
        AiTurn turn=AiTurn.parse(JsonData.object("reply","[SILENT]","purchase",confirmed()).toString(),true);
        assertEquals("[SILENT]",turn.reply);assertNotNull(turn.purchase);assertEquals("山间咖啡",turn.purchase.merchant);
        assertNull(AiTurn.parse(JsonData.object("reply","[SILENT]","purchase",confirmed().put("address","private")).toString(),true).purchase);
        try{AiTurn.parse(JsonData.object("purchase",confirmed()).toString(),true);fail();}catch(AiReplyException expected){}
        assertNull(AiTurn.parse(JsonData.object("reply","好","purchase",confirmed()).toString(),false).purchase);
    }
    @Test public void ConfirmedObservationCreatesAnEditablePurchaseFactWithoutFinancialFields(){
        MemoryBook memory=new MemoryBook("{}");PurchaseBook book=new PurchaseBook("{}");
        assertEquals(1,book.observe(paid(),memory,memory.revision(),NOW));
        JSONObject item=memory.snapshot().optJSONArray("items").optJSONObject(0);
        assertEquals("purchase",item.optString("source"));assertEquals("other",item.optString("category"));assertTrue(item.optString("text").contains("山间咖啡"));assertTrue(item.optString("text").contains("冰美式"));
        String saved=book.serialize();assertFalse(saved.contains("支付成功"));assertFalse(saved.contains("evidence"));assertFalse(saved.contains("payment"));assertFalse(saved.contains("address"));assertFalse(saved.contains("amount"));
    }
    @Test public void SameScreenRepeatedAcrossReloadDoesNotAddPurchases()throws Exception{
        MemoryBook memory=new MemoryBook("{}");PurchaseBook book=new PurchaseBook("{}");
        book.observe(paid(),memory,memory.revision(),NOW);book=new PurchaseBook(book.serialize());
        assertEquals(0,book.observe(paid(),memory,memory.revision(),NOW+10000));assertEquals(1,memory.snapshot().optJSONArray("items").length());
        assertEquals(1,new JSONObject(book.serialize()).optJSONArray("records").optJSONObject(0).optInt("count"));
    }
    @Test public void ThreeDifferentDaysCreateRepeatedPurchaseTendencyNotTastePreference(){
        MemoryBook memory=new MemoryBook("{}");PurchaseBook book=new PurchaseBook("{}");
        for(int i=0;i<3;i++)assertEquals(1,book.observe(paid(),memory,memory.revision(),NOW+i*86400000L));
        assertEquals(1,memory.snapshot().optJSONArray("items").length());JSONObject row=memory.snapshot().optJSONArray("items").optJSONObject(0);
        assertEquals("preference",row.optString("category"));assertTrue(row.optString("text").contains("不代表口味喜好"));
    }
    @Test public void ManySameDayOrdersDoNotBecomeTastePreferences(){
        MemoryBook memory=new MemoryBook("{}");PurchaseBook book=new PurchaseBook("{}");
        for(int i=0;i<3;i++)book.observe(paid(),memory,memory.revision(),NOW+i*PurchaseBook.DEDUP_MS);
        assertEquals("other",memory.snapshot().optJSONArray("items").optJSONObject(0).optString("category"));
    }
    @Test public void DisabledAutomaticMemoryAndChangedRevisionPreventLearning(){
        MemoryBook memory=new MemoryBook("{}");PurchaseBook book=new PurchaseBook("{}");long old=memory.revision();memory.configure(true,false);
        assertEquals(0,book.observe(paid(),memory,memory.revision(),NOW));memory.configure(true,true);
        assertEquals(0,book.observe(paid(),memory,old,NOW));assertEquals(0,memory.snapshot().optJSONArray("items").length());
    }
    @Test public void DeletingMemoryRemovesPlainPurchaseFactsAndDoesNotImmediatelyRecreateThem(){
        MemoryBook memory=new MemoryBook("{}");PurchaseBook book=new PurchaseBook("{}");book.observe(paid(),memory,memory.revision(),NOW);
        String id=memory.snapshot().optJSONArray("items").optJSONObject(0).optString("id");memory.delete(id);book.prune(memory);
        assertFalse(book.serialize().contains("山间咖啡"));assertFalse(book.serialize().contains("冰美式"));
        assertEquals(0,book.observe(paid(),memory,memory.revision(),NOW+1000));
    }
    @Test public void MerchantAndProductBoundariesDoNotMergeDifferentPurchases()throws Exception{
        MemoryBook memory=new MemoryBook("{}");PurchaseBook book=new PurchaseBook("{}");
        assertEquals(1,book.observe(PurchaseObservation.parse(confirmed().put("merchant","茶").put("products",new JSONArray().put("奶茶"))),memory,memory.revision(),NOW));
        assertEquals(1,book.observe(PurchaseObservation.parse(confirmed().put("merchant","茶奶").put("products",new JSONArray().put("茶"))),memory,memory.revision(),NOW));
        assertEquals(2,memory.snapshot().optJSONArray("items").length());
    }
    @Test public void FullMemoryDoesNotReplaceExistingFacts(){
        MemoryBook memory=new MemoryBook("{}");for(int i=0;i<MemoryBook.LIMIT;i++)memory.save("","已有记忆"+i,"other","manual",NOW);
        PurchaseBook book=new PurchaseBook("{}");assertEquals(0,book.observe(paid(),memory,memory.revision(),NOW));assertEquals(MemoryBook.LIMIT,memory.snapshot().optJSONArray("items").length());
    }
}
