package com.requiem.pet;
import java.io.*;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AiEventStreamTest {
    @Test public void finalSseEventWithoutBlankSeparatorIsNotLost()throws Exception{
        String finalData="data: "+JsonData.object("choices",new JSONArray().put(JsonData.object("index",0,"delta",JsonData.object("content","最终答案"),"finish_reason","stop"))).toString();
        for(String tail:new String[]{"","\n","\r\n"})assertEquals("最终答案",AiEventStream.read(new StringReader(finalData+tail),false,text->{}));
        assertEquals("收到",AiEventStream.read(new StringReader(delta("收到")+"data: [DONE]"),false,text->{}));
    }
    @Test public void unseparatedContentStillRequiresCompletionAndReasonsAreNotCalledEmpty()throws Exception{
        try{AiEventStream.read(new StringReader(delta("半句话").trim()),false,text->{});fail();}catch(IOException error){assertTrue(error.getMessage().contains("中断"));}
        String thinking="data: "+JsonData.object("choices",new JSONArray().put(JsonData.object("delta",JsonData.object("reasoning_content","PRIVATE_REASONING")))).toString()+"\n\n";
        try{AiEventStream.read(new StringReader(thinking+finish("stop")),false,text->{assertEquals("",text);});fail();}
        catch(AiReplyException error){assertEquals(AiReplyException.Kind.THINKING,error.kind);assertFalse(error.getMessage().contains("PRIVATE_REASONING"));}
    }
    private String delta(String text)throws Exception{return "data: "+JsonData.object("choices",new JSONArray().put(JsonData.object("index",0,"delta",JsonData.object("content",text)))).toString()+"\n\n";}
    private String finish(String reason)throws Exception{return "data: "+JsonData.object("choices",new JSONArray().put(JsonData.object("index",0,"finish_reason",reason,"delta",new JSONObject()))).toString()+"\n\ndata: [DONE]\n\n";}
    @Test public void unicodeAndMultipleDeltasAppearBeforeFinalCommit()throws Exception{
        List<String> shown=new ArrayList<>();String answer=AiEventStream.read(new StringReader(": keepalive\n\n"+delta("你好")+delta("，今天星期日。")+finish("stop")),false,shown::add);
        assertEquals("你好，今天星期日。",answer);assertTrue(shown.contains("你好"));assertEquals(answer,shown.get(shown.size()-1));
    }
    @Test public void memoryMetadataAndReasoningNeverEnterPreviewEvenWithCharacterSplits()throws Exception{
        String raw=JsonData.object("memories",new JSONArray().put(JsonData.object("reply","NOT_VISIBLE","text","PRIVATE_METADATA")),"reply","你好\n\"朋友\"😀","forget",new JSONArray()).toString();
        StringBuilder events=new StringBuilder("data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"PRIVATE_REASONING\"}}]}\n\n");
        for(int i=0;i<raw.length();i++)events.append(delta(raw.substring(i,i+1)));
        events.append(finish("stop"));List<String> shown=new ArrayList<>();
        AiTurn turn=AiTurn.parse(AiEventStream.read(new StringReader(events.toString()),true,shown::add),true);
        assertEquals("你好\n\"朋友\"😀",turn.reply);
        for(String text:shown){assertFalse(text.contains("NOT_VISIBLE"));assertFalse(text.contains("PRIVATE_"));assertFalse(text.contains("memories"));if(!text.isEmpty())assertFalse(Character.isHighSurrogate(text.charAt(text.length()-1)));}
        assertTrue(shown.contains(turn.reply));
    }
    @Test public void unicodeEscapesAndIncompleteEscapesWaitForCompleteCharacters(){
        assertEquals("你",StreamPreview.text("{\"reply\":\"\\u4f60\\u",true));
        assertEquals("",StreamPreview.text("{\"reply\":\"\\ud83d",true));
        assertEquals("😀",StreamPreview.text("```json\n{\"reply\":\"\\ud83d\\ude00",true));
        assertEquals("",StreamPreview.text("{\"memories\":[{\"reply\":\"secret\"}]",true));
    }
    @Test public void truncatedConnectionDoesNotMasqueradeAsCompletedReply()throws Exception{
        try{AiEventStream.read(new StringReader(delta("半句话")),false,text->{});fail();}catch(IOException failure){assertTrue(failure.getMessage().contains("中断"));}
        try{AiEventStream.read(new StringReader("data: invalid json\n\n"),false,text->{});fail();}catch(IOException failure){assertTrue(failure.getMessage().contains("不兼容"));}
    }
    @Test public void lengthLimitsPreservePartialTextAndContentFilterRefusesIt()throws Exception{
        AiReplyRecovery.Result result=AiReplyRecovery.fetch(false,structured->AiEventStream.read(new StringReader(delta("未完的正文")+finish("length")),false,text->{}));
        assertEquals("未完的正文",result.turn.reply);assertTrue(result.notice.contains("输出上限"));
        try{AiEventStream.read(new StringReader(delta("不能显示")+finish("content_filter")),false,text->{});fail();}catch(IOException failure){assertTrue(failure.getMessage().contains("未提供"));}
    }
    @Test public void cancellationConsumerStopsReadingWithoutFormatRetry()throws Exception{
        try{AiEventStream.read(new StringReader(delta("你好")+finish("stop")),false,text->{throw new java.util.concurrent.CancellationException();});fail();}catch(java.util.concurrent.CancellationException expected){}
    }
    @Test public void oversizedLineIsRejectedBeforeBufferingAnUnboundedEvent()throws Exception{
        try{AiEventStream.read(new StringReader("data: "+"x".repeat(1024*1024+1)),false,text->{});fail();}catch(IOException failure){assertTrue(failure.getMessage().contains("过长"));}
    }
    @Test public void customTransportSeesStreamingFlagButKeepsExistingFinalParser()throws Exception{
        AiHttpClient client=new AiHttpClient((endpoint,key,body)->{
            assertTrue(body.optBoolean("stream"));
            assertEquals("https://api.deepseek.com/chat/completions",endpoint);
            return AiProtocol.response(200,JsonData.object("choices",new JSONArray().put(JsonData.object("message",JsonData.object("content","连接正常"),"finish_reason","stop"))).toString());
        });
        JSONObject request=AiProtocol.request("deepseek-flash","角色",new JSONArray(),"你好",null,false);
        assertEquals("连接正常",client.sendStreaming("https://api.deepseek.com","placeholder",request,false,text->{}));
    }
}
