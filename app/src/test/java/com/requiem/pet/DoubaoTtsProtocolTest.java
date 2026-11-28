package com.requiem.pet;

import org.json.JSONObject;
import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;

import static org.junit.Assert.*;

public class DoubaoTtsProtocolTest {
    @Test public void requestKeepsTheWholeReplyAndUsesPcm() throws Exception {
        String text = "大家好。今天想聊一件小事，待会儿再接着说。";
        JSONObject payload = DoubaoTtsProtocol.request(text,new DoubaoTtsProtocol.Profile(
            "preset","zh_female_shuangkuaisisi_uranus_bigtts",100,0,100))
            .getJSONObject("req_params");
        assertEquals(text,payload.getString("text"));
        assertEquals("zh_female_shuangkuaisisi_uranus_bigtts",payload.getString("speaker"));
        assertEquals("pcm",payload.getJSONObject("audio_params").getString("format"));
        assertEquals(24000,payload.getJSONObject("audio_params").getInt("sample_rate"));
    }

    @Test public void forwardsAudioFragmentsInOrderAndSkipsMetadata() throws Exception {
        ByteArrayOutputStream decoded = new ByteArrayOutputStream();
        DoubaoTtsProtocol.read(new StringReader("event: 352\ndata: {\"code\":0,\"data\":\"AQID\"}\n\n"
            + "event: 351\ndata: {\"code\":0,\"data\":null}\n\n"
            + "data: {\"code\":0,\"data\":\"BA==\"}\n\n"
            + "event: 152\ndata: {\"code\":20000000,\"data\":null}\n\n"),decoded::write);
        assertArrayEquals(new byte[]{1,2,3,4},decoded.toByteArray());
    }

    @Test public void distinguishesPermissionFailureAndIncompleteStream() {
        IOException denied = assertThrows(IOException.class,() -> DoubaoTtsProtocol.read(
            new StringReader("{\"code\":45000000,\"data\":null}"),ignored -> fail()));
        assertTrue(denied.getMessage().contains("未授权"));
        IOException truncated = assertThrows(IOException.class,() -> DoubaoTtsProtocol.read(
            new StringReader("data: {\"code\":0,\"data\":\"AQI=\"}"),ignored -> {}));
        assertTrue(truncated.getMessage().contains("提前结束"));
    }

    @Test public void supportsChunkedJsonWithOrWithoutLineBreaks() throws Exception {
        ByteArrayOutputStream decoded = new ByteArrayOutputStream();
        DoubaoTtsProtocol.read(new StringReader("{\n\"code\":0,\"data\":\"AQI=\",\"sentence\":{\"text\":\"}测试\"}}"
            + "{\"code\":20000000,\"data\":null}"),false,decoded::write);
        assertArrayEquals(new byte[]{1,2},decoded.toByteArray());
    }

    @Test public void preservesTheServerCodeAndDetailForDiagnostics() {
        DoubaoTtsProtocol.ServiceException failure=assertThrows(DoubaoTtsProtocol.ServiceException.class,
            () -> DoubaoTtsProtocol.read(new StringReader("data: {\"code\":55000000,\"message\":\"backend error\"}"),ignored -> fail()));
        assertEquals(55000000,failure.code);
        assertEquals("backend error",failure.detail);
        assertFalse(failure.resourceMismatch());
    }

    @Test public void oldPresetsResolveToTheirOfficialTwoPointZeroIds() {
        assertEquals("zh_female_shuangkuaisisi_uranus_bigtts",
            DoubaoVoiceSettings.savedSpeaker("zh_female_shuangkuaisisi_moon_bigtts"));
        assertEquals("zh_female_wenrouxiaoya_uranus_bigtts",
            DoubaoVoiceSettings.savedSpeaker("zh_female_wenrouxiaoya_moon_bigtts"));
        assertEquals("zh_female_vv_uranus_bigtts",
            DoubaoVoiceSettings.savedSpeaker("zh_female_vv_uranus_bigtts"));
        assertFalse(DoubaoVoiceSettings.supported("zh_female_shuangkuaisisi_moon_bigtts"));
    }

    @Test public void recognizesTheResourceMismatchReturnedInTheApp() {
        DoubaoTtsProtocol.ServiceException failure=new DoubaoTtsProtocol.ServiceException(
            55000000,"resource ID is mismatched with speaker related resource");
        assertTrue(failure.resourceMismatch());
    }

    @Test public void clonedVoicesUseTheirSynthesisResourceAndConvertControls() throws Exception {
        String[] versions={"icl1","icl1-concurr","icl2","icl3"};
        String[] resources={"seed-icl-1.0","seed-icl-1.0-concurr","seed-icl-2.0","seed-icl-2.0"};
        for(int i=0;i<versions.length;i++){
            DoubaoTtsProtocol.Profile p=new DoubaoTtsProtocol.Profile(versions[i],"S_example",130,-3,70);
            assertEquals(resources[i],p.resource);
            assertTrue(p.endpoint(true).endsWith("/unidirectional/sse"));
            JSONObject req=DoubaoTtsProtocol.request("测试",p).getJSONObject("req_params");
            assertEquals("S_example",req.getString("speaker"));
            assertEquals(30,req.getJSONObject("audio_params").getInt("speech_rate"));
            assertEquals(-30,req.getJSONObject("audio_params").getInt("loudness_rate"));
            assertEquals(-3,new JSONObject(req.getString("additions")).getJSONObject("post_process").getInt("pitch"));
        }
    }

    @Test public void iclV3UsesTheDocumentedStreamingHost() {
        DoubaoTtsProtocol.Profile profile=new DoubaoTtsProtocol.Profile("icl3","S_example",100,0,100);
        assertEquals("https://openspeech.bytedance.com/api/v3/tts/unidirectional/sse",profile.endpoint(true));
        assertEquals("https://openspeech.bytedance.com/api/v3/tts/unidirectional",profile.endpoint(false));
        assertThrows(IllegalArgumentException.class,()->new DoubaoTtsProtocol.Profile("icl3","x/y",100,0,100));
    }
}
