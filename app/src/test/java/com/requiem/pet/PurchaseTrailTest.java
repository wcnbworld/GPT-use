package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class PurchaseTrailTest {
    static final String APP="shop.example";static final long NOW=10000;
    JSONObject checkout(){return JsonData.object("confirmed",false,"current",true,"status","checkout","evidence","确认订单","merchant","山间咖啡","products",new JSONArray().put("冰美式"));}
    JSONObject paid(String ref){return JsonData.object("confirmed",true,"current",true,"status","payment_success","evidence","支付成功","checkout_ref",ref,"same_checkout",true);}
    String stage(PurchaseTrail trail){assertNull(trail.accept(checkout(),APP,1,NOW,""));return PurchaseTrail.reference(trail.context(APP,1,NOW+1));}
    @Test public void checkoutAloneIsNotAMemoryButLaterPaymentCanUseItsNames(){
        PurchaseTrail trail=new PurchaseTrail();String ref=stage(trail);assertFalse(ref.isEmpty());
        MemoryBook memory=new MemoryBook("{}");PurchaseBook book=new PurchaseBook("{}");
        assertEquals(0,memory.snapshot().optJSONArray("items").length());
        PurchaseObservation confirmed=trail.accept(paid(ref),APP,1,NOW+2000,ref);assertNotNull(confirmed);assertEquals("山间咖啡",confirmed.merchant);assertEquals("冰美式",confirmed.products.get(0));
        assertEquals(1,book.observe(confirmed,memory,memory.revision(),1791878400000L));assertEquals("",trail.context(APP,1,NOW+2001));
        assertFalse(book.serialize().contains("checkout_ref"));assertFalse(book.serialize().contains("支付成功"));
        assertNull(trail.accept(paid(ref),APP,1,NOW+3000,ref));
    }
    @Test public void browsingUnpaidAndHistoricalPagesCannotConfirmAPurchase()throws Exception{
        for(String status:new String[]{"browse","cart","history","payment_pending"}){PurchaseTrail trail=new PurchaseTrail();assertNull(trail.accept(checkout().put("status",status),APP,1,NOW,""));assertEquals("",trail.context(APP,1,NOW));}
        PurchaseTrail trail=new PurchaseTrail();String ref=stage(trail);
        for(String evidence:new String[]{"下单成功","待付款","付款中","商家已接单","已完成"})assertNull(trail.accept(paid(ref).put("evidence",evidence),APP,1,NOW+1000,ref));
        assertNull(trail.accept(paid(ref).put("current",false),APP,1,NOW+1000,ref));assertNull(trail.accept(paid(ref).put("same_checkout",false),APP,1,NOW+1000,ref));
    }
    @Test public void appReferenceExpiryRevisionAndExplicitClearPreventStaleAssociation(){
        for(int mode=0;mode<6;mode++){
            PurchaseTrail trail=new PurchaseTrail();String ref=stage(trail);
            if(mode==5)trail.clear();
            assertNull(trail.accept(paid(mode==1?"wrong":ref),mode==0?"another.app":APP,mode==4?2:1,mode==3?NOW-1:mode==2?NOW+PurchaseTrail.TTL+1:NOW+1000,ref));
        }
    }
    @Test public void changingTheCheckoutInvalidatesTheOldReference()throws Exception{
        PurchaseTrail trail=new PurchaseTrail();String old=stage(trail);
        assertNull(trail.accept(checkout().put("products",new JSONArray().put("热拿铁")),APP,1,NOW+1000,old));
        String next=PurchaseTrail.reference(trail.context(APP,1,NOW+1001));assertNotEquals(old,next);
        assertNull(trail.accept(paid(old),APP,1,NOW+2000,old));
        assertEquals("热拿铁",trail.accept(paid(next),APP,1,NOW+2001,next).products.get(0));
    }
    @Test public void repeatedCheckoutDoesNotKeepCandidateAliveForever(){
        PurchaseTrail trail=new PurchaseTrail();String ref=stage(trail);assertNull(trail.accept(checkout(),APP,1,NOW+PurchaseTrail.TTL-1,ref));
        assertNull(trail.accept(paid(ref),APP,1,NOW+PurchaseTrail.TTL+1,ref));
    }
    @Test public void cancellationAndMismatchedVisibleMerchantClearTheCandidate()throws Exception{
        PurchaseTrail trail=new PurchaseTrail();String ref=stage(trail);
        assertNull(trail.accept(paid(ref).put("merchant","另一家咖啡"),APP,1,NOW+1000,ref));assertEquals("",trail.context(APP,1,NOW+1001));
        ref=stage(trail);assertNull(trail.accept(JsonData.object("confirmed",false,"current",true,"status","cancelled","evidence","订单已取消"),APP,1,NOW+1000,ref));assertNull(trail.accept(paid(ref),APP,1,NOW+2000,ref));
    }
    @Test public void unknownOrPrivateFieldsNeverEnterTheCandidateOrConfirmation()throws Exception{
        PurchaseTrail trail=new PurchaseTrail();assertNull(trail.accept(checkout().put("address","private"),APP,1,NOW,""));assertEquals("",trail.context(APP,1,NOW));
        assertNull(trail.accept(checkout().put("products",new JSONArray().put("订单号123456789")),APP,1,NOW,""));assertEquals("",trail.context(APP,1,NOW));
        String ref=stage(trail);assertNull(trail.accept(paid(ref).put("amount",1),APP,1,NOW+1000,ref));
    }
    @Test public void currentCompleteSuccessStillWorksWithoutACheckoutAndRoundtripsEnvelope()throws Exception{
        JSONObject direct=checkout().put("confirmed",true).put("status","payment_success").put("evidence","支付完成");
        AiTurn turn=AiTurn.parse(JsonData.object("reply","[SILENT]","purchase",direct).toString(),true);
        assertNotNull(turn.purchase);assertNotNull(new PurchaseTrail().accept(turn.purchaseData,APP,1,NOW,""));
        AiTurn staged=AiTurn.parse(JsonData.object("reply","[SILENT]","purchase",checkout()).toString(),true);assertNull(staged.purchase);assertEquals("checkout",staged.purchaseData.optString("status"));
        assertNull(AiTurn.parse(JsonData.object("reply","好","purchase",checkout()).toString(),false).purchaseData);
    }
}
