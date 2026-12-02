package com.requiem.pet;

import org.json.JSONObject;
import java.io.IOException;

/** Gemini 3/4 cannot disable reasoning. Use the lowest broadly supported effort. */
final class GeminiGeneration {
    static boolean noThinking(String model){return "gemini-2.5-flash-lite".equals(model);}
    static JSONObject nativeConfig(String model)throws org.json.JSONException {
        JSONObject thinking=noThinking(model)?JsonData.object("thinkingBudget",0):JsonData.object("thinkingLevel","LOW");
        return JsonData.object("maxOutputTokens",noThinking(model)?4096:8192,"thinkingConfig",thinking);
    }
    static void apply(String endpoint,JSONObject request)throws IOException {
        if(!"google".equals(AiProvider.identify(endpoint)))return;
        String model=request.optString("model");if(!model.startsWith("gemini-"))return;
        try{
            request.put("reasoning_effort",noThinking(model)?"none":"low");
            // Gemini counts hidden thoughts against the same completion allowance.
            request.put("max_tokens",Math.max(request.optInt("max_tokens"),noThinking(model)?4096:8192));
        }catch(org.json.JSONException invalid){throw new IOException("Gemini请求参数无效",invalid);}
    }
}
