package com.requiem.pet;
import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class WebSearchClient {
    interface Transport{Response post(String endpoint,String key,JSONObject body)throws IOException;}
    static final class Response{final int status;final String body;Response(int status,String body){this.status=status;this.body=body;}}
    private volatile JSONObject lastUsage=new JSONObject();
    JSONObject usage(){return AutomationState.copy(lastUsage);}
    private final Transport transport;private volatile HttpsURLConnection active;
    WebSearchClient(){transport=this::network;}WebSearchClient(Transport value){transport=value;}
    JSONArray search(String backend,String key,String model,String query)throws Exception{
        lastUsage=new JSONObject();
        if(!backend.equals("deepseek")&&!backend.equals("doubao")&&!backend.equals("doubao-plugin")&&!backend.equals("tavily")&&!backend.equals("google"))throw new IllegalArgumentException("未知搜索服务，未发送密钥");
        if(key==null||key.isEmpty())throw new IOException("google".equals(backend)?"请先在日常或一起看接口保存Google Gemini模型和API Key":"deepseek".equals(backend)?"请先保存官方DeepSeek API Key，原生搜索复用同一Key，无需豆包或Tavily":"搜索密钥未配置；豆包原生联网需要已配置的豆包接口，Tavily需要独立搜索Key");
        JSONObject request="google".equals(backend)?GeminiSearchProtocol.request(model,query):"deepseek".equals(backend)?DeepSeekSearchProtocol.request(model,query):!"tavily".equals(backend)?WebSearchProtocol.ark(model,query,backend):WebSearchProtocol.tavily(query);
        Response result=transport.post("google".equals(backend)?GeminiSearchProtocol.endpoint(model):"deepseek".equals(backend)?DeepSeekSearchProtocol.ENDPOINT:!"tavily".equals(backend)?WebSearchProtocol.ARK:WebSearchProtocol.TAVILY,key,request);
        try{JSONObject usage=new JSONObject(result.body).optJSONObject("usage");if(usage!=null)lastUsage=usage;else if("google".equals(backend))lastUsage=GeminiSearchProtocol.usage(new JSONObject(result.body));}catch(JSONException ignored){}
        WebSearchProtocol.check(result.status,backend,result.body);try{return WebSearchProtocol.parse(backend,result.body);}catch(JSONException invalid){throw new IOException("搜索服务回复格式不兼容，未生成联网回答");}
    }
    static java.util.Map<String,String> headers(String endpoint,String key){
        java.util.Map<String,String> values=new java.util.LinkedHashMap<>();if(GeminiSearchProtocol.official(endpoint)){values.put("x-goog-api-key",key);return values;}values.put("Authorization","Bearer "+key);
        if(DeepSeekSearchProtocol.ENDPOINT.equals(endpoint)){values.put("x-api-key",key);values.put("anthropic-version","2023-06-01");}
        return values;
    }
    private Response network(String endpoint,String key,JSONObject request)throws IOException{
        HttpsURLConnection c=(HttpsURLConnection)new URL(endpoint).openConnection();active=c;
        try{c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(45000);c.setRequestMethod("POST");c.setDoOutput(true);for(java.util.Map.Entry<String,String> header:headers(endpoint,key).entrySet())c.setRequestProperty(header.getKey(),header.getValue());c.setRequestProperty("Content-Type","application/json; charset=utf-8");byte[] body=request.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(body.length);try(OutputStream out=c.getOutputStream()){out.write(body);}int status=c.getResponseCode();
            boolean success=status>=200&&status<300;
            InputStream source=success?c.getInputStream():c.getErrorStream();if(source==null)return new Response(status,"");
            try(InputStream in=source;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>(success?1024*1024:65536)){if(!success)return new Response(status,"");throw new IOException("搜索返回内容过大，已停止读取");}out.write(buffer,0,n);}return new Response(status,new String(out.toByteArray(),StandardCharsets.UTF_8));}
        }finally{active=null;c.disconnect();}
    }
    void cancel(){HttpsURLConnection c=active;if(c!=null)c.disconnect();}
}
