package com.requiem.pet;
import org.json.JSONObject;

/** Explicit Ark switches, including ep- endpoints; never leak vendor parameters to other hosts. */
final class AiThinking {
    static String require(String mode,String endpoint){
        if(!mode.equals("default")&&!mode.equals("enabled")&&!mode.equals("disabled"))
            throw new IllegalArgumentException("思考模式设置无效");
        if(!mode.equals("default")&&!AiProvider.identify(endpoint).equals("doubao"))
            throw new IllegalArgumentException("思考模式开关目前支持豆包火山方舟接口，其他接口请选择接口默认");
        return mode;
    }
    static void apply(JSONObject request,String endpoint,String mode)throws Exception{
        require(mode,endpoint);
        if(!AiProvider.identify(endpoint).equals("doubao"))return;
        if(mode.equals("default"))request.remove("thinking");
        else request.put("thinking",new JSONObject().put("type",mode));
        // Reasoning consumes the same output allowance on some models. Keep the visible reply short,
        // but don't starve enabled reasoning with the fast-mode 160-token budget.
        if(mode.equals("enabled"))request.put(request.has("max_completion_tokens")?"max_completion_tokens":"max_tokens",4096);
    }
}
