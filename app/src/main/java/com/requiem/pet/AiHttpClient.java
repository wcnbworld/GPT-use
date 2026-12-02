package com.requiem.pet;

import org.json.JSONObject;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class AiHttpClient {
    public interface Transport { String send(String endpoint, String key, JSONObject body) throws IOException; }
    private volatile HttpsURLConnection active;
    private volatile JSONObject lastUsage=new JSONObject();
    JSONObject usage(){return AutomationState.copy(lastUsage);}
    private final Transport transport;
    private final boolean networkTransport;
    public AiHttpClient() { transport = this::network;networkTransport=true; }
    public AiHttpClient(Transport transport) { this.transport = transport;networkTransport=false; }
    public String send(String endpoint, String key, JSONObject body) throws IOException {
        lastUsage=new JSONObject();
        if (key == null || key.trim().isEmpty()) throw new IOException("请先在 AI 设置中保存 API Key");
        GeminiGeneration.apply(endpoint,body);
        return transport.send(AiProtocol.endpoint(endpoint), key, body);
    }
    private String network(String endpoint, String key, JSONObject body) throws IOException {
        return network(endpoint,key,body,false,null);
    }
    public String sendStreaming(String endpoint,String key,JSONObject body,boolean structured,java.util.function.Consumer<String> progress)throws IOException{
        lastUsage=new JSONObject();
        if(key==null||key.trim().isEmpty())throw new IOException("请先在 AI 设置中保存 API Key");
        GeminiGeneration.apply(endpoint,body);
        try{body.put("stream",true);}catch(org.json.JSONException invalid){throw new IOException("请求格式无效");}
        if(!networkTransport)return transport.send(AiProtocol.endpoint(endpoint),key,body);
        return network(AiProtocol.endpoint(endpoint),key,body,structured,progress);
    }
    private String network(String endpoint,String key,JSONObject body,boolean structured,java.util.function.Consumer<String> progress)throws IOException{
        HttpsURLConnection connection = (HttpsURLConnection) new URL(endpoint).openConnection();
        active = connection;
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000); connection.setReadTimeout(45000);
            connection.setRequestMethod("POST"); connection.setDoOutput(true);
            connection.setRequestProperty("Authorization", "Bearer " + key);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            if(progress!=null)connection.setRequestProperty("Accept","text/event-stream, application/json");
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream stream = connection.getOutputStream()) { stream.write(payload); }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) return AiProtocol.response(status, "");
            if(progress!=null&&String.valueOf(connection.getContentType()).toLowerCase(java.util.Locale.ROOT).contains("text/event-stream")){
                try(InputStream stream=connection.getInputStream()){return AiEventStream.read(new InputStreamReader(stream,StandardCharsets.UTF_8),structured,progress);}
            }
            try (InputStream stream = connection.getInputStream(); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = stream.read(buffer)) != -1) {
                    if (data.size() + count > 1024 * 1024) throw new IOException("接口回复过长，已停止读取");
                    data.write(buffer, 0, count);
                }
                String payloadText=data.toString(StandardCharsets.UTF_8.name());
                try{JSONObject usage=new JSONObject(payloadText).optJSONObject("usage");if(usage!=null)lastUsage=usage;}catch(org.json.JSONException ignored){}
                return AiProtocol.response(status,payloadText);
            }
        } finally { active = null; connection.disconnect(); }
    }
    public void cancel() { HttpsURLConnection connection = active; if (connection != null) connection.disconnect(); }
}
