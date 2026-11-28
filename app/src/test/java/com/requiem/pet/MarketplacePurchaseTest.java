package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class MarketplacePurchaseTest {
    private JSONObject request(String pkg,boolean manual)throws Exception{
        JSONObject r=AiProtocol.request("deepseek-flash","角色",new JSONArray(),"观察本单","test",!manual,"",false,true);
        PurchaseProtocol.enrich(r,"{\"checkout_ref\":\"local-ref\"}",manual,new ForegroundContext.Info("ready","root",pkg,"应用"));return r;
    }
    private String system(JSONObject r)throws Exception{return r.getJSONArray("messages").getJSONObject(0).getString("content");}
    @Test public void taobaoRulesDistinguishSellerSkuAndPaidItemsFromRecommendations()throws Exception{
        JSONObject r=request("com.taobao.taobao",false);String s=system(r);
        assertTrue(s.contains("淘宝："));assertTrue(s.contains("实际店铺名"));assertTrue(s.contains("可见SKU"));assertTrue(s.contains("推荐商品不属于本单"));
        assertTrue(s.contains("多店多单无法确定哪单付款时不合并"));assertTrue(s.contains("local-ref"));assertTrue(s.contains("待收货"));
        assertEquals(1536,r.getInt("max_tokens"));assertEquals("json_object",r.getJSONObject("response_format").getString("type"));
        assertEquals("data:image/jpeg;base64,test",r.getJSONArray("messages").getJSONObject(1).getJSONArray("content").getJSONObject(1).getJSONObject("image_url").getString("url"));
    }
    @Test public void bothMeituanAppsUseTheSameOrderBoundaryAndExplicitManualConfirmation()throws Exception{
        for(String pkg:new String[]{"com.sankuai.meituan","com.sankuai.meituan.takeout"}){
            String s=system(request(pkg,true));assertTrue(s.contains("美团："));assertTrue(s.contains("套餐选项"));assertTrue(s.contains("打包费、配送费"));
            assertTrue(s.contains("user_confirmed"));assertTrue(s.contains("不同订单不能拼接"));assertTrue(s.contains("本页的具体一单"));
        }
    }
    @Test public void cachedOrUnverifiedOrLookalikeIdentityCannotSelectPlatformRules(){
        assertEquals("",PurchaseProtocol.platform(ForegroundContext.recent("com.taobao.taobao","淘宝",1)));
        assertEquals("",PurchaseProtocol.platform(ForegroundContext.unknown("permission")));
        assertEquals("",PurchaseProtocol.platform(new ForegroundContext.Info("ready","root","com.taobao.taobao.fake","淘宝")));
    }
    @Test public void platformCheckoutLabelsOnlyStageNamesAndNeverProvePayment(){
        MemoryBook memory=new MemoryBook("{}");
        for(String label:new String[]{"支付订单","确认支付","去付款","提交订单并支付"}){
            PurchaseTrail trail=new PurchaseTrail();JSONObject v=JsonData.object("confirmed",false,"current",true,"status","checkout","evidence",label,"merchant","店铺","products",new JSONArray().put("商品"));
            assertTrue(PurchaseTrail.checkoutEvidence(label));assertNull(trail.accept(v,"com.taobao.taobao",0,1000,""));
            assertFalse(trail.context("com.taobao.taobao",0,1001).isEmpty());assertFalse(PurchaseObservation.success(label));
        }
        assertEquals(0,memory.snapshot().optJSONArray("items").length());
        assertFalse(PurchaseTrail.checkoutEvidence("立即购买"));assertFalse(PurchaseTrail.checkoutEvidence("加入购物车"));
    }
    @Test public void marketplaceOrderStatesStillCannotBePromotedToPaymentProof(){
        for(String label:new String[]{"待发货","待收货","交易完成","确认收货","商家已接单","配送中","已送达","待评价"}){
            JSONObject v=JsonData.object("confirmed",true,"current",true,"status","payment_success","evidence",label,"merchant","店铺","products",new JSONArray().put("商品"));
            assertNull(new PurchaseTrail().accept(v,"com.sankuai.meituan",0,1000,""));assertFalse(PurchaseObservation.success(label));
        }
    }
}
