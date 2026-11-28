package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class PurchaseReliabilityTest {
    private static final String APP="shop.example";
    private JSONObject checkout(){return JsonData.object("confirmed",false,"current",true,"status","checkout","evidence","确认订单","merchant","山姆会员商店","products",new JSONArray().put("被芯 200×230cm").put("牛奶 1L"));}
    private JSONObject paid(String ref){return JsonData.object("confirmed",true,"current",true,"status","payment_success","evidence","支付成功","checkout_ref",ref,"same_checkout",true);}
    private String stage(PurchaseTrail trail){trail.accept(checkout(),APP,1,1000,"");return PurchaseTrail.reference(trail.context(APP,1,1001));}
    @Test public void explicitSuccessAcceptsOnlyFormattingDifferencesNotNegativeOrUnpaidStatuses(){
        for(String text:new String[]{"支付成功！"," 付款成功。 ","支付\n完成"})assertTrue(PurchaseObservation.success(text));
        for(String text:new String[]{"未支付成功","支付失败","是否支付成功","待支付","下单成功","商家已接单","支付成功待确认","待发货"})assertFalse(PurchaseObservation.success(text));
    }
    @Test public void completePaidPageCanContainKnownLinkFieldsButNoPrivateFields()throws Exception{
        JSONObject value=checkout().put("confirmed",true).put("status","payment_success").put("evidence","支付成功！").put("checkout_ref","unused").put("same_checkout",true);
        PurchaseObservation confirmed=new PurchaseTrail().accept(value,APP,1,1000,"");assertNotNull(confirmed);assertEquals(2,confirmed.products.size());
        assertNull(new PurchaseTrail().accept(value.put("address","private"),APP,1,1000,""));
    }
    @Test public void paymentRoundtripWithinTenMinutesCanResolveButExpiredRevisionOrAppCannot(){
        PurchaseTrail trail=new PurchaseTrail();String ref=stage(trail);
        assertNotNull(trail.accept(paid(ref),APP,1,8*60000,ref));
        for(int mode=0;mode<3;mode++){
            trail=new PurchaseTrail();ref=stage(trail);
            assertNull(trail.accept(paid(ref),mode==0?"other.app":APP,mode==1?2:1,mode==2?1001+PurchaseTrail.TTL:8*60000,ref));
        }
    }
    @Test public void reorderedBasketDoesNotRefreshExpiryOrChangeItsReference()throws Exception{
        PurchaseTrail trail=new PurchaseTrail();String ref=stage(trail);
        JSONObject same=checkout().put("merchant","山姆 会员商店").put("products",new JSONArray().put("牛奶１L").put("被芯200×230cm"));
        trail.accept(same,APP,1,PurchaseTrail.TTL-1,ref);
        assertEquals(ref,PurchaseTrail.reference(trail.context(APP,1,PurchaseTrail.TTL)));
        assertEquals("",trail.context(APP,1,1001+PurchaseTrail.TTL));
    }
    @Test public void linkageAllowsWhitespaceButNotAProductWithDifferentSpecifications()throws Exception{
        PurchaseTrail trail=new PurchaseTrail();String ref=stage(trail);
        JSONObject success=paid(ref).put("merchant","山姆 会员商店").put("products",new JSONArray().put("牛奶１L"));
        assertNotNull(trail.accept(success,APP,1,2000,ref));
        trail=new PurchaseTrail();ref=stage(trail);
        assertNull(trail.accept(paid(ref).put("products",new JSONArray().put("牛奶2L")),APP,1,2000,ref));
        assertEquals("",trail.context(APP,1,2001));
    }
    @Test public void retriesAreBoundedNeedACheckoutAndNeverCreateAPurchase()throws Exception{
        PurchaseTrail trail=new PurchaseTrail();assertFalse(trail.recheck(null,APP,1,1000));String ref=stage(trail);
        assertTrue(trail.recheck(null,APP,1,2000));assertTrue(trail.recheck(paid("wrong"),APP,1,7000));assertFalse(trail.recheck(null,APP,1,12000));
        assertNull(trail.accept(paid(ref).put("same_checkout",false),APP,1,13000,ref));
        assertFalse(trail.recheck(null,"other.app",1,14000));
        trail.clear();assertFalse(trail.recheck(null,APP,1,15000));
    }
    @Test public void extractionBudgetAndJsonFormatDoNotLengthenVisibleComments()throws Exception{
        for(boolean manual:new boolean[]{false,true}){
            JSONObject request=AiProtocol.request("deepseek-flash","角色",new JSONArray(),"看看画面","test",!manual,"",false,true);
            PurchaseProtocol.enrich(request,"",manual);
            assertEquals(1536,request.getInt("max_tokens"));assertEquals("json_object",request.getJSONObject("response_format").getString("type"));
            assertTrue(request.getJSONArray("messages").getJSONObject(0).getString("content").contains(manual?"user_confirmed":"20至50字"));
        }
    }
    @Test public void dedupAndFullMemoryAreExplainedRatherThanReportedAsUnknownFailure(){
        PurchaseObservation observation=ManualPurchase.parse(JsonData.object("status","user_confirmed","merchant","店铺","products",new JSONArray().put("商品")));
        MemoryBook memory=new MemoryBook("{}");PurchaseBook book=new PurchaseBook("{}");long now=1791878400000L;
        assertEquals(1,book.observe(observation,memory,memory.revision(),now));
        assertEquals(0,book.observe(observation,memory,memory.revision(),now+1));assertTrue(book.lastResult().contains("6小时内去重"));
        memory=new MemoryBook("{}");for(int i=0;i<MemoryBook.LIMIT;i++)memory.save("","用户记忆"+i,"other","manual",now);
        assertEquals(0,new PurchaseBook("{}").observe(null,memory,memory.revision(),now));
        book=new PurchaseBook("{}");assertEquals(0,book.observe(observation,memory,memory.revision(),now));assertTrue(book.lastResult().contains("长期记忆已满"));assertEquals(MemoryBook.LIMIT,memory.snapshot().optJSONArray("items").length());
    }
}
