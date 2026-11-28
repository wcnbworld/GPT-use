package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import java.util.*;
import static org.junit.Assert.*;
public class ScreenshotWatchFlowTest {
    @Test public void verifiedWindowFrameReachesVisualModelWithoutProjectionAndIsNotRepeated()throws Exception{
        ScreenWindowTarget target=new ScreenWindowTarget(7,"com.example.shop","商店");
        assertTrue(target.app.verified());assertEquals("window",target.app.source);
        ForegroundContext.Info foreground=new ForegroundContext.Info("ready","root","com.example.shop","商店");
        assertEquals(target.app.key(),foreground.key());
        boolean allowed=AutoWatchPolicy.frameAllowed(target.app,foreground,Collections.singleton("com.example.shop"));assertTrue(allowed);
        int[] pixels=new int[ScreenChangePolicy.COLUMNS*ScreenChangePolicy.ROWS*9];Arrays.fill(pixels,0xffffffff);
        ScreenChangePolicy.Signature frame=ScreenshotPixels.read(1080,2400,pixels,new int[0],1080,2400);
        WatchCapturePolicy sampling=new WatchCapturePolicy();int ticket=sampling.begin(0,12,true);assertTrue(sampling.complete(ticket,200,true));
        TogetherWatchPolicy gate=new TogetherWatchPolicy();
        assertFalse(gate.eligible(200,frame,allowed&&sampling.fresh(200,12),false,target.app.key()));
        assertTrue(gate.eligible(850,frame,allowed&&sampling.fresh(850,12),false,target.app.key()));
        assertFalse(AiRoutePolicy.requiresProjection(true,false,false,true));
        final int[] calls={0};
        AiHttpClient model=new AiHttpClient((url,key,body)->{calls[0]++;String system=body.optJSONArray("messages").optJSONObject(0).optString("content");assertTrue(system.contains("\"screen_sharing_active\":false"));assertTrue(system.contains("\"image_attached_this_turn\":true"));return "我偏向先比较规格，再决定要不要买。";});
        JSONObject request=AiProtocol.request("visual-example","角色",new JSONArray(),TogetherWatchPolicy.prompt(),"test-jpeg",true,"",false,true);
        AnswerRules.enrich(request,true,false,false,false,false);
        gate.attempted(850,3);assertFalse(model.send("https://example.com/v1/chat/completions","placeholder",request).isEmpty());gate.completed(1500,frame,true);
        assertFalse(gate.eligible(5000,frame,allowed&&sampling.fresh(5000,12),false,target.app.key()));assertEquals(1,calls[0]);
        assertFalse(AutoWatchPolicy.frameAllowed(target.app,new ForegroundContext.Info("ready","root","com.example.other","其他"),Collections.singleton("com.example.shop")));
    }
    @Test public void rejectsInvalidOrSystemWindowIdentity(){
        for(String pkg:new String[]{"","unknown","com.android.systemui"})try{new ScreenWindowTarget(1,pkg,"窗口");fail();}catch(IllegalArgumentException expected){}
        try{new ScreenWindowTarget(-1,"com.example.shop","窗口");fail();}catch(IllegalArgumentException expected){}
    }
}
