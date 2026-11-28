package com.requiem.pet;
import android.content.*;
import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.net.*;
import java.io.*;
import java.util.*;

/** Public RSS requests contain no API key, screenshot, conversation or financial records. */
final class NewsReader {
    private final android.content.SharedPreferences prefs;
    private volatile HttpsURLConnection active;
    NewsReader(Context c){prefs=c.getSharedPreferences("news",0);}
    boolean enabled(){return prefs.getBoolean("enabled",true);}
    String source(){return prefs.getString("source","mixed");}
    int seconds(){return prefs.getInt("seconds",3600);}
    synchronized void configure(boolean enabled,String source,int seconds){NewsFeed.validSource(source);NewsFeed.interval(seconds);if(!prefs.edit().putBoolean("enabled",enabled).putString("source",source).putInt("seconds",seconds).putString("status",enabled?"设置已保存，等待播报；也可试播一条":"新闻自动播报已关闭").commit())throw new IllegalArgumentException("新闻设置保存失败");}
    synchronized boolean eligible(long now){return enabled()&&new NewsRotation(prefs.getString("rotation","{}")).eligible(now,seconds());}
    NewsFeed.Article next(long now)throws IOException{
        String preference=source(),first=NewsFeed.preferred(preference,prefs.getInt("count",0));
        prefs.edit().putString("status","正在读取公开新闻源…").apply();
        NewsRotation rotation=new NewsRotation(prefs.getString("rotation","{}"));IOException failure=null;
        try{NewsFeed.Article article=withBody(load(first,now),rotation,now);if(article!=null)return article;}catch(IOException e){failure=e;}
        if(preference.equals("mixed")){try{NewsFeed.Article article=withBody(load(first.equals("bbc")?"chinanews":"bbc",now),rotation,now);if(article!=null)return article;}catch(IOException e){failure=e;}}
        if(failure!=null)throw failure;return null;
    }
    private NewsFeed.Article withBody(List<NewsFeed.Article> items,NewsRotation rotation,long now){
        List<NewsFeed.Article> candidates=new ArrayList<>(items);
        for(int attempt=0;attempt<3;attempt++){NewsFeed.Article article=rotation.choose(candidates,now);if(article==null)break;candidates.remove(article);article.body=body(article);if(NewsContent.substantive(article.body,article.title))return article;}
        return null;
    }
    private String body(NewsFeed.Article article){
        status("正在读取新闻正文并生成摘要…");
        try{String html=new String(fetch(article.link),java.nio.charset.StandardCharsets.UTF_8);String full=NewsContent.article(html);if(NewsContent.substantive(full,article.title))return full;}catch(IOException ignored){}
        return article.body;
    }
    private List<NewsFeed.Article> load(String source,long now)throws IOException{
        List<NewsFeed.Article> articles=new ArrayList<>();long fetched=prefs.getLong("fetched_"+source,0);
        if(now>=fetched&&now-fetched<15*60000L){JSONArray cache;try{cache=new JSONArray(prefs.getString("cache_"+source,"[]"));}catch(Exception ignored){cache=new JSONArray();}for(int i=0;i<cache.length();i++){JSONObject a=cache.optJSONObject(i);if(a!=null){NewsFeed.Article article=new NewsFeed.Article(a.optString("title"),a.optString("link"),a.optString("source"),a.optLong("published"));article.body=a.optString("body");articles.add(article);}}}
        if(articles.isEmpty()){
            articles=NewsFeed.parse(fetch(NewsFeed.endpoint(source)),NewsFeed.source(source),now);JSONArray cache=new JSONArray();for(NewsFeed.Article a:articles)cache.put(a.json());
            prefs.edit().putString("cache_"+source,cache.toString()).putLong("fetched_"+source,now).apply();
        }
        if(!source.equals("bbc"))articles.removeIf(a->a.link.contains("/gj/"));return articles;
    }
    synchronized void spoke(NewsFeed.Article article,long now){NewsRotation rotation=new NewsRotation(prefs.getString("rotation","{}"));rotation.spoke(article,now);prefs.edit().putString("rotation",rotation.encoded()).putString("latest",article.json().toString()).putInt("count",prefs.getInt("count",0)+1).putString("status","已播报；近期相同标题或链接会略过").apply();}
    synchronized void failed(String message,long now){NewsRotation rotation=new NewsRotation(prefs.getString("rotation","{}"));rotation.failed(now);prefs.edit().putString("rotation",rotation.encoded()).putString("status",message).apply();}
    JSONObject snapshot(){JSONObject latest;try{latest=new JSONObject(prefs.getString("latest","{}"));}catch(Exception e){latest=new JSONObject();}return JsonData.object("enabled",enabled(),"source",source(),"seconds",seconds(),"status",prefs.getString("status","等待下一次新闻播报；也可以试播一条"),"nextAt",new NewsRotation(prefs.getString("rotation","{}")).nextAt(seconds()),"latest",latest);}
    private byte[] fetch(String endpoint)throws IOException{
        URL url=new URL(endpoint);for(int redirect=0;redirect<4;redirect++){
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();active=c;
            try{c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(10000);c.setRequestProperty("User-Agent","PocketCompanion-News/0.2.53");int code=c.getResponseCode();
                if(code>=300&&code<400){URL next=new URL(url,c.getHeaderField("Location"));if(!"https".equals(next.getProtocol())||!url.getHost().equals(next.getHost()))throw new IOException("新闻源跳转不可用");url=next;continue;}
                if(code!=200)throw new IOException("新闻源暂时不可用");try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>512*1024)throw new IOException("新闻源内容过长");out.write(buffer,0,n);}return out.toByteArray();}
            }finally{active=null;c.disconnect();}
        }throw new IOException("新闻源跳转过多");
    }
    void status(String message){prefs.edit().putString("status",message).apply();}
    void cancel(){HttpsURLConnection c=active;if(c!=null)c.disconnect();}
}
