package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AnswerRulesTest {
    private JSONObject request(boolean attached)throws Exception{
        JSONArray history=new JSONArray().put(JsonData.object("role","assistant","content","我是模型，不能查看手机信息或图片。"));
        return AiProtocol.request("deepseek-flash","自定义人设",history,"现在能看到什么",attached?"test-jpeg":null,false);
    }
    @Test public void oneShotImageCanBeSeenWithoutAnActiveSharingSession()throws Exception{
        JSONObject r=request(true);AnswerRules.enrich(r,true,false,false,false,false);
        String system=r.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(system.contains("\"image_attached_this_turn\":true"));
        assertTrue(system.contains("\"screen_sharing_active\":false"));
        assertTrue(system.contains("单次截屏"));
        assertTrue(r.getJSONArray("messages").getJSONObject(2).get("content") instanceof JSONArray);
    }
    @Test public void actualRequestIncludesCurrentFactsAndCorrectsOldBlanketRefusals()throws Exception{
        JSONObject r=request(true);
        r.getJSONArray("messages").getJSONObject(0).put("content",r.getJSONArray("messages").getJSONObject(0).getString("content")+DeviceInfo.context(JsonData.object("battery_percent",61,"app_version","1.2-test")));
        AnswerRules.enrich(r,true,false,false,true,true);
        String system=r.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(system.startsWith("自定义人设"));assertTrue(system.contains("历史拒答"));
        assertTrue(system.contains("缺少某项数据时先回答已知部分"));assertTrue(system.contains("不能为了避免说不知道而编造"));
        assertTrue(system.contains("61"));assertTrue(system.contains("1.2-test"));assertTrue(system.contains("\"image_attached_this_turn\":true"));
        JSONArray content=r.getJSONArray("messages").getJSONObject(2).getJSONArray("content");
        assertEquals("data:image/jpeg;base64,test-jpeg",content.getJSONObject(1).getJSONObject("image_url").getString("url"));
    }
    @Test public void screenSessionIsNotMistakenForAttachedImageOrWebEvidence()throws Exception{
        JSONObject r=request(false);AnswerRules.enrich(r,false,false,false,true,true);
        String system=r.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(system.contains("\"image_attached_this_turn\":false"));assertTrue(system.contains("\"screen_sharing_active\":true"));
        assertTrue(system.contains("\"web_searched_this_turn\":false"));assertTrue(system.contains("开启共享不等于这条消息已附图"));
        assertTrue(r.getJSONArray("messages").getJSONObject(2).get("content") instanceof String);
    }
    @Test public void cameraAndInactiveScreenRemainSeparateChannels()throws Exception{
        JSONObject r=request(true);AnswerRules.enrich(r,true,true,false,false,true);
        String system=r.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(system.contains("\"image_source\":\"camera\""));assertTrue(system.contains("\"screen_frame_ready\":false"));
        assertTrue(system.contains("摄像头图片也不是手机截图"));
    }
    @Test public void responseRulesDoNotOverrideSpecializedEnvelopesOrShortWatchReplies()throws Exception{
        JSONObject r=AiProtocol.request("deepseek-flash","角色",new JSONArray(),"看看",null,false,"已保存的记忆",true);
        String system=r.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(system.contains("reply"));assertTrue(system.contains("memories"));
        assertEquals("json_object",r.getJSONObject("response_format").getString("type"));
        assertTrue(TogetherWatchPolicy.replyInstructions().contains("20–50字"));
        assertTrue(system.contains("已请求不等于成功完成"));
    }
}
