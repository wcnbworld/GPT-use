package com.requiem.pet;

/** One explicit click, one consent result, at most one screenshot request. */
final class QuickScreenAsk {
    static final String PROMPT="请根据这张当前屏幕截图，像身边的朋友自然评论一两句，给一个有依据的小判断或建议。商品或外卖可谈选择，信息不足就直说；不要逐项复述页面，也不要假定已经购买。";
    private String token="";private boolean granted;
    String begin(){token=java.util.UUID.randomUUID().toString();granted=false;return token;}
    boolean pending(){return !token.isEmpty();}
    boolean pending(String id){return pending()&&token.equals(id);}
    boolean permission(String id,boolean allowed){if(!pending(id)||granted)return false;if(!allowed){cancel();return false;}granted=true;return true;}
    boolean claim(String id){if(!pending(id)||!granted)return false;cancel();return true;}
    void cancel(){token="";granted=false;}
}
