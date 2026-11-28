package com.requiem.pet;
import org.json.*;
import java.util.*;

/** Only allowlisted, confirmed current success-page observations reach local storage. */
final class PurchaseObservation {
    final String merchant;final List<String> products;
    private PurchaseObservation(String merchant,List<String> products){this.merchant=merchant;this.products=products;}
    static boolean sensitive(String text){return java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFKC).replaceAll("[\\s-]", "").matches("(?is).*(address|order[_ -]?(id|number)|payment|phone(number)?[:=]|电话号码|手机号|地址|收货人|配送地址|送达地址|订单号|订单编号|交易号|流水号|付款金额|支付金额|实付|银行卡|账户|验证码|密码|身份证|经度|纬度|[省市区县路街巷弄].*[0-9]+号|[￥¥$]|[0-9]{6,}|https?://).*" );}
    static boolean name(String value,int max){return value.chars().noneMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT)&&!value.trim().isEmpty()&&value.length()<=max&&!sensitive(value)&&!value.matches("(?s).*[\\r\\n{}<>].*");}
    static String evidence(String text){return text==null?"":java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFKC).replaceAll("[\\s\\p{Z}。！!，,：:]","");}
    static boolean success(String evidence){return Arrays.asList("支付成功","付款成功","购买成功","交易成功","已付款","付款已完成","支付完成","付款完成","已支付","订单支付成功").contains(evidence(evidence));}
    static boolean sameName(String a,String b){return java.text.Normalizer.normalize(a,java.text.Normalizer.Form.NFKC).replaceAll("[\\s\\p{Z}]","").equals(java.text.Normalizer.normalize(b,java.text.Normalizer.Form.NFKC).replaceAll("[\\s\\p{Z}]",""));}
    static PurchaseObservation parse(JSONObject value){
        if(value==null)return null;
        Set<String> allowed=new HashSet<>(Arrays.asList("confirmed","current","status","evidence","merchant","products"));
        for(java.util.Iterator<String> i=value.keys();i.hasNext();)if(!allowed.contains(i.next()))return null;
        if(!Boolean.TRUE.equals(value.opt("confirmed"))||!Boolean.TRUE.equals(value.opt("current"))||!"payment_success".equals(value.optString("status")))return null;
        String evidence=value.optString("evidence");
        if(!success(evidence))return null;
        if(!(value.opt("merchant") instanceof String))return null;
        String merchant=value.optString("merchant").trim();if(!name(merchant,40))return null;
        JSONArray items=value.optJSONArray("products");if(items==null||items.length()<1||items.length()>6)return null;
        List<String> products=new ArrayList<>();for(int n=0;n<items.length();n++){
            Object raw=items.opt(n);if(!(raw instanceof String))return null;String product=((String)raw).trim();
            if(!name(product,60))return null;if(!products.contains(product))products.add(product);
        }
        return new PurchaseObservation(merchant,products);
    }
}
