package com.requiem.pet;
import org.json.*;
import java.util.*;
final class NewsRotation {
    private long lastBroadcast,lastFailure;private JSONArray recent=new JSONArray();
    NewsRotation(String raw){try{JSONObject obj=new JSONObject(raw);lastBroadcast=obj.optLong("lastBroadcast");lastFailure=obj.optLong("lastFailure");JSONArray old=obj.optJSONArray("recent");if(old!=null)for(int i=Math.max(0,old.length()-1000);i<old.length();i++)recent.put(old.opt(i));}catch(Exception ignored){}}
    String encoded(){return JsonData.object("lastBroadcast",lastBroadcast,"lastFailure",lastFailure,"recent",recent).toString();}
    long nextAt(int seconds){return Math.max(lastBroadcast+NewsFeed.interval(seconds)*1000L,lastFailure+15*60000L);}
    boolean eligible(long now,int seconds){if(lastBroadcast>now||lastFailure>now){lastBroadcast=0;lastFailure=0;}return now>=nextAt(seconds);}
    NewsFeed.Article choose(List<NewsFeed.Article> articles,long now){for(NewsFeed.Article a:articles){if(a.published>now+300000||now-a.published>48*3600000L)continue;boolean seen=false;for(int i=0;i<recent.length();i++){JSONObject row=recent.optJSONObject(i);if(row!=null&&now-row.optLong("time")<7*86400000L&&(a.title.equals(row.optString("title"))||a.link.equals(row.optString("link")))){seen=true;break;}}if(!seen)return a;}return null;}
    void spoke(NewsFeed.Article article,long now){lastBroadcast=now;lastFailure=0;recent.put(JsonData.object("title",article.title,"link",article.link,"time",now));while(recent.length()>1000)recent.remove(0);}
    void failed(long now){lastFailure=now;}
}
