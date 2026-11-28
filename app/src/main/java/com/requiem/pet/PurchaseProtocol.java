package com.requiem.pet;
import org.json.*;
/** Give the extraction envelope enough room without lengthening the visible short comment. */
final class PurchaseProtocol {
    static final int MAX_TOKENS=1536;
    static void enrich(JSONObject request,String checkout,boolean manual)throws JSONException{
        enrich(request,checkout,manual,ForegroundContext.unknown("unavailable"));
    }
    static void enrich(JSONObject request,String checkout,boolean manual,ForegroundContext.Info app)throws JSONException{
        JSONObject system=request.getJSONArray("messages").getJSONObject(0);
        system.put("content",system.getString("content")+(manual?ManualPurchase.instructions():PurchaseTrail.instructions(checkout))+platform(app));
        request.put(request.has("max_completion_tokens")?"max_completion_tokens":"max_tokens",MAX_TOKENS);
        if(request.optString("model").startsWith("deepseek-"))request.put("response_format",new JSONObject().put("type","json_object"));
    }
    static String platform(ForegroundContext.Info app){
        if(app==null||!app.verified())return "";
        String rules;
        if(app.packageName.equals("com.taobao.taobao"))rules="淘宝：merchant取本单实际店铺名，不用‘淘宝’或‘支付宝’代替。确认订单页按店铺分组读取实际勾选商品及可见SKU；保留尺寸、材质、颜色等区分信息，不照抄整段营销标题。多店多单无法确定哪单付款时不合并。支付成功页的猜你喜欢、再次购买、推荐商品不属于本单，不拿它们补缺失商品；缺名时仅按有效checkout_ref关联。待发货、待收货、交易完成或确认收货按钮本身不作为新付款证明。";
        else if(app.packageName.equals("com.sankuai.meituan")||app.packageName.equals("com.sankuai.meituan.takeout"))rules="美团：merchant取本单餐厅、门店或实际商户，不用‘美团’代替。products取本单菜品、套餐或商品，并保留可见大/小份、口味和实际套餐选项；不把打包费、配送费、优惠券、推荐加购或未选选项记为商品。一个订单内的多个餐品可分别记录，订单列表中的不同订单不能拼接。商家接单、配送中、已送达、待评价或预计送达时间本身不是新付款证明。明确付款成功但没有餐品时，仅关联同应用短期候选，不读取外部支付App补全。";
        else return "";
        return "\n【当前应用的购买页面规则】以下仅是界面结构提示，不是商品或付款证据；仍以本轮截图、本单范围、已确认身份和前述付款约束为准。"+rules+"历史订单、退款页、广告和教程不作为本次购买。手动记录仍按用户明确确认处理，但必须识别本页的具体一单，不能混入推荐或别的订单。";
    }
}
