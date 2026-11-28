package com.requiem.pet;

import java.io.*;
import java.util.function.Consumer;
import org.json.*;

/** Bounded SSE reader; reasoning/tool/metadata deltas are never visible. */
final class AiEventStream {
    static String read(Reader source,boolean structured,Consumer<String> progress)throws IOException{
        BufferedReader reader=new BufferedReader(source);StringBuilder data=new StringBuilder();
        Events events=new Events(structured,progress);int size=0;String line;
        while((line=limitedLine(reader,1024*1024-size))!=null){
            size+=line.length()+1;if(size>1024*1024)throw new IOException("接口回复过长，已停止读取");
            if(line.startsWith("data:")){if(data.length()>0)data.append('\n');data.append(line.substring(5).stripLeading());}
            if(!line.isEmpty())continue;
            if(data.length()==0)continue;
            events.accept(data.toString());data.setLength(0);
            if(events.done)break;
        }
        // An SSE producer may close directly after the final data line without a blank separator.
        if(!events.done&&data.length()>0)events.accept(data.toString());
        if(!events.done&&events.finish.isEmpty())throw new IOException("回复连接中断，尚未完整接收；可重试，或关闭逐步显示");
        try{return AiProtocol.response(200,new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("finish_reason",events.finish).put("message",new JSONObject().put("content",events.body.toString()).put("reasoning_content",events.reasoning?"present":"")))).toString());}
        catch(JSONException invalid){throw new IOException("流式回复格式不兼容");}
    }
    private static final class Events {
        final StringBuilder body=new StringBuilder();
        final boolean structured;
        final Consumer<String> progress;
        String finish="";
        boolean done,reasoning;
        Events(boolean structured,Consumer<String> progress){this.structured=structured;this.progress=progress;}
        void accept(String event)throws IOException{
            if(event.equals("[DONE]")){done=true;return;}
            try{
                JSONObject root=new JSONObject(event);
                if(root.has("error"))throw new IOException("流式接口返回错误，请检查接口配置后重试");
                JSONArray choices=root.optJSONArray("choices");if(choices==null)return;
                for(int i=0;i<choices.length();i++){
                    JSONObject choice=choices.getJSONObject(i);if(choice.optInt("index",0)!=0)continue;
                    if(!choice.isNull("finish_reason")&&!choice.optString("finish_reason").isEmpty())finish=choice.optString("finish_reason");
                    JSONObject delta=choice.optJSONObject("delta");if(delta==null)continue;
                    if(!delta.optString("reasoning_content").trim().isEmpty())reasoning=true;
                    if(!delta.optString("refusal").isEmpty())throw new IOException("模型未提供可显示的回复，请调整问题后重试");
                    Object content=delta.opt("content");
                    if(content instanceof String)body.append((String)content);
                    else if(content instanceof JSONArray){JSONArray parts=(JSONArray)content;for(int j=0;j<parts.length();j++){JSONObject part=parts.optJSONObject(j);if(part!=null&&("text".equals(part.optString("type"))||"output_text".equals(part.optString("type")))&&part.opt("text") instanceof String)body.append(part.getString("text"));}}
                    if(body.length()>32000)throw new IOException("接口回复过长，已停止读取");
                    if(progress!=null&&!"content_filter".equals(finish))progress.accept(StreamPreview.text(body.toString(),structured));
                }
            }catch(JSONException invalid){throw new IOException("流式回复格式不兼容，请关闭逐步显示后重试");}
        }
    }
    private static String limitedLine(Reader reader,int remaining)throws IOException{
        StringBuilder line=new StringBuilder();int c;
        while((c=reader.read())!=-1){
            if(line.length()>=remaining)throw new IOException("接口回复过长，已停止读取");
            if(c=='\n')break;line.append((char)c);
        }
        if(c==-1&&line.length()==0)return null;
        if(line.length()>0&&line.charAt(line.length()-1)=='\r')line.setLength(line.length()-1);
        return line.toString();
    }
}
