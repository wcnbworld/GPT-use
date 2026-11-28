package com.requiem.pet;
import org.junit.Test;
import java.util.*;
import org.json.*;
import static org.junit.Assert.*;

public class AiRoutePolicyTest {
    @Test public void ordinaryAttachmentsUseOneShotWithoutStartingTogetherOrProjection(){
        assertTrue(AiRoutePolicy.singleShot(true,false,true));
        assertFalse(AiRoutePolicy.singleShot(false,false,true));
        assertFalse(AiRoutePolicy.singleShot(true,true,true));
        assertFalse(AiRoutePolicy.singleShot(true,false,false));
        assertFalse(AiRoutePolicy.watch(false,true));
        assertFalse(AiRoutePolicy.requiresProjection(true,false,false,AiRoutePolicy.singleShot(true,false,true)));
        assertTrue(AiRoutePolicy.requiresProjection(true,false,false,AiRoutePolicy.singleShot(true,true,true)));
    }
    @Test public void capturedQuickImageRemainsUsableAfterProjectionStops(){
        assertTrue(AiRoutePolicy.requiresProjection(true,false,false,false));
        assertFalse(AiRoutePolicy.requiresProjection(true,false,false,true));
        assertFalse(AiRoutePolicy.requiresProjection(true,false,true,false));
        assertFalse(AiRoutePolicy.requiresProjection(true,true,false,false));
        assertFalse(AiRoutePolicy.requiresProjection(false,false,false,false));
    }
    @Test public void ImagesInTogetherWatchUseSeparateProfileAndTextAlwaysUsesDaily(){
        assertFalse(AiRoutePolicy.watch(false,false));assertFalse(AiRoutePolicy.watch(true,false));
        assertFalse(AiRoutePolicy.watch(false,true));assertTrue(AiRoutePolicy.watch(true,true));
    }
    @Test public void MigrationCopiesEncryptedKeysWithoutCopyingPersonalOrBehaviorFields(){
        Map<String,Object> daily=new HashMap<>();daily.put("endpoint","https://api.deepseek.com/chat/completions");daily.put("model","deepseek-chat");daily.put("imageSupport",false);
        daily.put("secret:api.deepseek.com","encrypted-a");daily.put("iv:api.deepseek.com","nonce-a");daily.put("secret:api.openai.com","encrypted-b");daily.put("iv:api.openai.com","nonce-b");
        daily.put("persona","我的角色设定");daily.put("proactive",true);daily.put("intervalSeconds",45);daily.put("bubbleSeconds",8);
        Map<String,Object> watch=AiRoutePolicy.migrate(daily);
        assertEquals("encrypted-a",watch.get("secret:api.deepseek.com"));assertEquals("encrypted-b",watch.get("secret:api.openai.com"));assertEquals(false,watch.get("imageSupport"));
        assertFalse(watch.containsKey("persona"));assertFalse(watch.containsKey("proactive"));assertFalse(watch.containsKey("intervalSeconds"));
        daily.put("secret:api.deepseek.com","daily-new-key");assertEquals("encrypted-a",watch.get("secret:api.deepseek.com"));
        watch.remove("secret:api.deepseek.com");assertEquals("daily-new-key",daily.get("secret:api.deepseek.com"));
    }
    @Test public void DifferentTokensAtTheSameProviderStayPairedWithTheirModels()throws Exception{
        List<String> requests=new ArrayList<>();
        AiHttpClient client=new AiHttpClient((endpoint,key,body)->{requests.add(key+":"+body.optString("model"));return AiProtocol.response(200,"{\"choices\":[{\"message\":{\"content\":\"好\"}}]}");});
        for(boolean image:new boolean[]{false,true,false}){
            boolean watch=AiRoutePolicy.watch(true,image);
            String key=watch?"watch-placeholder":"daily-placeholder",model=watch?"gpt-4o-mini":"gpt-4.1-mini";
            client.send("https://api.openai.com/v1",key,AiProtocol.request(model,"角色",new JSONArray(),"你好",image?"jpeg":null,false));
        }
        assertEquals(Arrays.asList("daily-placeholder:gpt-4.1-mini","watch-placeholder:gpt-4o-mini","daily-placeholder:gpt-4.1-mini"),requests);
    }
}
