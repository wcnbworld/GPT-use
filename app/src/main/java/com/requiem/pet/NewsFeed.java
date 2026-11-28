package com.requiem.pet;
import org.json.*;
import org.w3c.dom.*;
import javax.xml.parsers.*;
import org.xml.sax.InputSource;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.*;
import java.util.*;

/** Bounded RSS articles; public text is quoted as data for the summary model. */
final class NewsFeed {
    static final class Article {
        final String title,link,source; String body="",summary="";final long published;
        Article(String title,String link,String source,long published){this.title=title;this.link=link;this.source=source;this.published=published;}
        JSONObject json(){return JsonData.object("title",title,"link",link,"source",source,"published",published,"body",body,"summary",summary);}
        String broadcast(){return summary;}
    }
    static JSONArray displayHistory(JSONArray history){
        JSONArray shown=new JSONArray();boolean newsTurn=false;
        for(int i=0;i<history.length();i++){
            JSONObject original=history.optJSONObject(i);if(original==null)continue;
            String role=original.optString("role"),content=original.optString("content");
            if(role.equals("user")&&content.equals("[主动陪伴] [新闻简讯] 获取真实新闻")){newsTurn=true;continue;}
            try{JSONObject copy=new JSONObject(original.toString());if(newsTurn&&role.equals("assistant")){if(content.startsWith("一条新闻简讯："))copy.put("content",content.split("\\n",2)[0].substring("一条新闻简讯：".length()));newsTurn=false;}else if(role.equals("user"))newsTurn=false;shown.put(copy);}catch(JSONException ignored){}
        }return shown;
    }
    static String preferred(String preference,int count){validSource(preference);return preference.equals("mixed")?(count%4==3?"bbc":"chinanews"):preference;}
    static String source(String id){return "bbc".equals(id)?"BBC 中文":"中国新闻网";}
    static String endpoint(String id){return "bbc".equals(id)?"https://feeds.bbci.co.uk/zhongwen/simp/rss.xml":"https://www.chinanews.com.cn/rss/scroll-news.xml";}
    static String validSource(String id){if(!"mixed".equals(id)&&!"chinanews".equals(id)&&!"bbc".equals(id))throw new IllegalArgumentException("请选择新闻来源");return id;}
    static int interval(int seconds){if(seconds<300||seconds>86400)throw new IllegalArgumentException("新闻间隔为5分钟到24小时");return seconds;}
    static boolean safeLink(String raw){try{URI uri=new URI(raw);String host=uri.getHost();return "https".equalsIgnoreCase(uri.getScheme())&&uri.getUserInfo()==null&&(uri.getPort()==-1||uri.getPort()==443)&&host!=null&&(host.equals("chinanews.com.cn")||host.endsWith(".chinanews.com.cn")||host.equals("chinanews.com")||host.endsWith(".chinanews.com")||host.equals("bbc.com")||host.endsWith(".bbc.com")||host.equals("bbc.co.uk")||host.endsWith(".bbc.co.uk"));}catch(Exception e){return false;}}
    static List<Article> parse(byte[] raw,String source,long now)throws IOException{
        if(raw.length>512*1024)throw new IOException("新闻源内容过长");
        String probe=new String(raw,StandardCharsets.ISO_8859_1).replace("\u0000","").toUpperCase(Locale.ROOT);
        if(probe.contains("<!DOCTYPE")||probe.contains("<!ENTITY"))throw new IOException("新闻源包含不支持的文档声明");
        try{
            DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();factory.setExpandEntityReferences(false);
            DocumentBuilder builder=factory.newDocumentBuilder();builder.setEntityResolver((publicId,systemId)->new InputSource(new StringReader("")));
            Document doc=builder.parse(new ByteArrayInputStream(raw));NodeList nodes=doc.getElementsByTagName("item");List<Article> out=new ArrayList<>();Set<String> unique=new HashSet<>();
            for(int i=0;i<Math.min(nodes.getLength(),100);i++){Element item=(Element)nodes.item(i);String title=text(item,"title").replaceAll("<[^>]*>","").replaceAll("\\s+"," ").trim(),link=text(item,"link").trim();
                if(link.startsWith("http://"))link="https://"+link.substring(7);
                long published;try{published=ZonedDateTime.parse(text(item,"pubDate").trim(),DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();}catch(Exception badDate){continue;}
                if(title.isEmpty()||title.length()>240||!safeLink(link)||published>now+300000||now-published>48*3600000L||!unique.add(title))continue;
                Article article=new Article(title,link,source,published); article.body=NewsContent.clean(text(item,"description")); out.add(article);
            }
            out.sort((a,b)->Long.compare(b.published,a.published));return out;
        }catch(Exception e){throw new IOException("新闻源暂时无法解析，未生成新闻",e);}
    }
    private static String text(Element item,String tag){NodeList values=item.getElementsByTagName(tag);return values.getLength()==0?"":values.item(0).getTextContent();}
}
