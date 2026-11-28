package com.requiem.pet;

import org.junit.Test;
import org.json.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CancellationException;
import static org.junit.Assert.*;

public class AiReplyRecoveryTest {
    @Test public void manualEmptyReplyCanRetryOnceWithoutRequiringMemoryMode()throws Exception{
        int[] attempts={0};
        AiReplyRecovery.Result result=AiReplyRecovery.fetch(false,true,structured->{
            assertFalse(structured);attempts[0]++;
            return AiProtocol.response(200,payload(attempts[0]==1?"":"完整回答","stop",""));
        });
        assertEquals(2,attempts[0]);assertEquals("完整回答",result.turn.reply);assertTrue(result.notice.contains("重试一次"));
        assertEquals(0,result.turn.memories.length());
    }
    @Test public void manualEmptyRecoveryIsBoundedAndDoesNotRetryTransportOrThinking()throws Exception{
        int[] attempts={0};
        try{AiReplyRecovery.fetch(false,true,structured->{attempts[0]++;return "";});fail();}
        catch(IOException error){assertTrue(error.getMessage().contains("自动重试后"));}assertEquals(2,attempts[0]);
        for(Exception failure:new Exception[]{new IOException("请求超时"),new java.util.concurrent.CancellationException(),new AiReplyException(AiReplyException.Kind.THINKING,"没有最终答案")}){
            attempts[0]=0;
            try{AiReplyRecovery.fetch(false,true,structured->{attempts[0]++;throw failure;});fail();}
            catch(Exception error){assertSame(failure,error);}assertEquals(1,attempts[0]);
        }
    }
    private String payload(Object content, String finish, String reasoning) {
        return JsonData.object("choices", new JSONArray().put(JsonData.object("finish_reason", finish,
            "message", JsonData.object("content", content, "reasoning_content", reasoning)))).toString();
    }
    @Test public void emptyNullAndWhitespaceBodiesAreTypedWithoutShowingReasoning() throws Exception {
        for (Object content : new Object[]{"", " \n ", JSONObject.NULL}) {
            try { AiProtocol.response(200, payload(content, "stop", "")); fail(); }
            catch (AiReplyException failure) { assertEquals(AiReplyException.Kind.EMPTY, failure.kind); }
        }
        try { AiProtocol.response(200, payload("", "length", "private internal analysis")); fail(); }
        catch (AiReplyException failure) {
            assertEquals(AiReplyException.Kind.THINKING, failure.kind); assertFalse(failure.formatRetryAllowed());
            assertFalse(failure.getMessage().contains("private internal analysis"));
        }
    }
    @Test public void lengthLimitedEmptyOutputIsExplainedAndVisiblePlainTextIsPreserved() throws Exception {
        try { AiProtocol.response(200, payload("", "length", "")); fail(); }
        catch (AiReplyException failure) { assertEquals(AiReplyException.Kind.LIMIT, failure.kind); assertTrue(failure.getMessage().contains("输出上限")); }
        int[] sends={0};
        AiReplyRecovery.Result partial=AiReplyRecovery.fetch(false,structured->{sends[0]++;return AiProtocol.response(200,payload("已有的普通回复","length",""));});
        assertEquals("已有的普通回复",partial.turn.reply);assertTrue(partial.notice.contains("输出上限"));assertEquals(1,sends[0]);
        AiReplyRecovery.Result recovered=AiReplyRecovery.fetch(true,structured->AiProtocol.response(200,payload(structured?"{\"reply\":\"没写完":"完整回复","length","")));
        assertEquals("完整回复",recovered.turn.reply);assertTrue(recovered.notice.contains("输出上限"));

    }
    @Test public void supportedTextBlocksAreCombinedWithoutObjectCoercion() throws Exception {
        JSONArray blocks = new JSONArray().put(JsonData.object("type", "text", "text", "你好，"))
            .put(JsonData.object("type", "output_text", "text", "我在这里。"));
        assertEquals("你好，我在这里。", AiProtocol.response(200, payload(blocks, "stop", "")));
        try { AiProtocol.response(200, payload(new JSONArray().put(JsonData.object("type", "text", "text", JsonData.object("secret", "internal"))), "stop", "")); fail(); }
        catch (IOException failure) { assertFalse(failure.getMessage().contains("internal")); assertFalse(failure instanceof AiReplyException); }
    }
    @Test public void completeEnvelopeAtTokenLimitKeepsReplyAndWarnsWithoutRetry()throws Exception{
        int[] sends={0};String envelope=JsonData.object("reply","长".repeat(2100),"memories",new JSONArray()).toString();
        AiReplyRecovery.Result result=AiReplyRecovery.fetch(true,structured->{sends[0]++;return AiProtocol.response(200,payload(envelope,"length",""));});
        assertEquals(2100,result.turn.reply.length());assertTrue(result.notice.contains("输出上限"));assertEquals(1,sends[0]);
    }
    @Test public void oversizedReplyReportsLocalLimitWithoutCuttingASurrogatePair()throws Exception{
        String text="长".repeat(11999)+"😀尾声";
        AiReplyRecovery.Result result=AiReplyRecovery.fetch(false,structured->AiProtocol.response(200,payload(text,"stop","")));
        assertEquals(11999,result.turn.reply.length());assertTrue(result.notice.contains("本机单次显示上限"));
    }
    @Test public void emptyMemoryOutputGetsExactlyOnePlainFallbackWithContextPreserved() throws Exception {
        List<JSONObject> requests = new ArrayList<>();
        AiHttpClient client = new AiHttpClient((endpoint, key, body) -> {
            requests.add(body);
            return AiProtocol.response(200, payload(requests.size() == 1 ? "" : "我在，小林。", "stop", ""));
        });
        String memories = "[{\"id\":\"m1\",\"text\":\"称呼我小林\"}]";
        AiReplyRecovery.Result result = AiReplyRecovery.fetch(true, structured -> client.send("https://api.deepseek.com", "placeholder",
            AiProtocol.request("deepseek-flash", "自定义角色", new JSONArray(), "你好", "jpeg", false, memories, structured)));
        assertEquals("我在，小林。", result.turn.reply); assertEquals(0, result.turn.memories.length()); assertFalse(result.notice.isEmpty());
        assertEquals(2, requests.size()); assertTrue(requests.get(0).has("response_format")); assertFalse(requests.get(1).has("response_format"));
        for (JSONObject body : requests) {
            assertEquals("disabled", body.getJSONObject("thinking").getString("type"));
            assertTrue(body.getJSONArray("messages").getJSONObject(0).getString("content").contains(memories));
            assertTrue(body.getJSONArray("messages").getJSONObject(0).getString("content").startsWith("自定义角色"));
            JSONArray attached = body.getJSONArray("messages").getJSONObject(1).getJSONArray("content");
            assertEquals("data:image/jpeg;base64,jpeg", attached.getJSONObject(1).getJSONObject("image_url").getString("url"));
        }
        assertEquals(1280, requests.get(0).getInt("max_tokens")); assertEquals(1024, requests.get(1).getInt("max_tokens"));
    }
    @Test public void successfulMemoryReplyMakesOnlyOneRequestAndKeepsMetadata() throws Exception {
        int[] count = {0};
        AiReplyRecovery.Result result = AiReplyRecovery.fetch(true, structured -> {
            count[0]++; assertTrue(structured);
            return JsonData.object("reply", "你好", "memories", new JSONArray().put(JsonData.object("text", "喜欢小说"))).toString();
        });
        assertEquals(1, count[0]); assertEquals(1, result.turn.memories.length()); assertEquals("", result.notice);
    }
    @Test public void damagedOrEmptyMemoryEnvelopesCanRecoverWithoutLeakingMetadata() throws Exception {
        for (String broken : new String[]{"{\"reply\":\"", "{\"reply\":\"\",\"memories\":[]}", "{\"memories\":[]}"}) {
            int[] count = {0};
            AiReplyRecovery.Result result = AiReplyRecovery.fetch(true, structured -> { count[0]++; return structured ? broken : "正常回复"; });
            assertEquals(2, count[0]); assertEquals("正常回复", result.turn.reply); assertEquals(0, result.turn.memories.length());
        }
    }
    @Test public void aSecondEmptyResponseEndsTheAttemptInsteadOfLooping() throws Exception {
        int[] count = {0};
        try { AiReplyRecovery.fetch(true, structured -> { count[0]++; return AiProtocol.response(200, payload("", "stop", "")); }); fail(); }
        catch (IOException failure) { assertTrue(failure.getMessage().contains("普通回复均未成功")); }
        assertEquals(2, count[0]);
    }
    @Test public void ordinaryFailuresRefusalsAndCancellationNeverTriggerARetry() throws Exception {
        for (int status : new int[]{400, 401, 402, 429, 500}) {
            int[] count = {0};
            try { AiReplyRecovery.fetch(true, structured -> { count[0]++; return AiProtocol.response(status, "untrusted output"); }); fail(); }
            catch (IOException failure) { assertFalse(failure.getMessage().contains("untrusted")); }
            assertEquals(1, count[0]);
        }
        for (Exception failure : new Exception[]{new IOException("网络超时"), new CancellationException(), new AiReplyException(AiReplyException.Kind.THINKING, "只有思考")}) {
            int[] count = {0}; try { AiReplyRecovery.fetch(true, structured -> { count[0]++; throw failure; }); fail(); }
            catch (Exception expected) { assertSame(failure, expected); } assertEquals(1, count[0]);
        }
        int[] count = {0};
        try { AiReplyRecovery.fetch(true, structured -> { count[0]++; return AiProtocol.response(200, payload("", "content_filter", "")); }); fail(); }
        catch (IOException failure) { assertFalse(failure instanceof AiReplyException); } assertEquals(1, count[0]);
    }
    @Test public void memoryDisabledAndProactiveEmptyRepliesDoNotStartFormatRetries() throws Exception {
        int[] count = {0}; try { AiReplyRecovery.fetch(false, structured -> { count[0]++; return ""; }); fail(); }
        catch (AiReplyException expected) { assertEquals(AiReplyException.Kind.EMPTY, expected.kind); }
        assertEquals(1, count[0]);
    }
    @Test public void cancellationBetweenAttemptsPreventsTheFallbackSend() throws Exception {
        int[] sends = {0};
        try {
            AiReplyRecovery.fetch(true, structured -> {
                if (!structured) throw new CancellationException();
                sends[0]++; return "";
            }); fail();
        } catch (CancellationException expected) { }
        assertEquals(1, sends[0]);
    }
}
