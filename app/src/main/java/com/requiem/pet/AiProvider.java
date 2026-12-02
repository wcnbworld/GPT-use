package com.requiem.pet;

import java.net.URI;

/** Provider identification and secret scope depend on the actual destination, not a UI label. */
final class AiProvider {
    static String scope(String endpoint) { return URI.create(AiProtocol.endpoint(endpoint)).getAuthority().toLowerCase(java.util.Locale.ROOT); }
    static String identify(String endpoint) {
        String host=URI.create(AiProtocol.endpoint(endpoint)).getHost().toLowerCase(java.util.Locale.ROOT);
        if(host.equals("api.deepseek.com"))return "deepseek";
        if(host.equals("api.openai.com"))return "openai";
        if(host.equals("ark.cn-beijing.volces.com"))return "doubao";
        if(host.equals("generativelanguage.googleapis.com"))return "google";
        return "custom";
    }
}
