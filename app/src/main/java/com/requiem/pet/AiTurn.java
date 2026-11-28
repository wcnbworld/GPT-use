package com.requiem.pet;

import java.io.IOException;
import org.json.*;

/** Decode the optional same-request memory envelope without showing metadata in chat. */
public final class AiTurn {
    public final String reply;
    public final JSONArray memories, forget;
    public JSONArray corrections=new JSONArray();
    final PurchaseObservation purchase;
    final JSONObject purchaseData;
    private AiTurn(String reply, JSONArray memories, JSONArray forget) {this(reply,memories,forget,(JSONObject)null);}
    private AiTurn(String reply,JSONArray memories,JSONArray forget,JSONObject purchaseData){
        this.purchaseData=purchaseData;this.purchase=PurchaseObservation.parse(purchaseData);
        this.reply = reply;
        this.memories = memories; this.forget = forget;
    }
    public static AiTurn parse(String content, boolean structured) throws IOException {
        String text = content.trim();
        if (structured) {
            String json = text.replaceFirst("(?i)^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "").trim();
            try {
                JSONObject root = new JSONObject(json);
                if (root.has("reply")) {
                    Object value = root.get("reply");
                    if (!(value instanceof String) || ((String)value).trim().isEmpty()) throw new AiReplyException(AiReplyException.Kind.STRUCTURE, "记忆格式中的回复内容为空，请重试");
                    JSONArray memories = root.optJSONArray("memories"), forget = root.optJSONArray("forget");
                    AiTurn turn=new AiTurn(((String)value).trim(), memories == null ? new JSONArray() : memories, forget == null ? new JSONArray() : forget,root.optJSONObject("purchase"));
                    turn.corrections=root.optJSONArray("corrections")==null?new JSONArray():root.getJSONArray("corrections");return turn;
                }
                if (root.has("memories") || root.has("forget") || root.has("corrections") || root.has("purchase")) throw new AiReplyException(AiReplyException.Kind.STRUCTURE, "记忆回复格式不完整，请重试");
            } catch (JSONException ignored) {
                if (json.startsWith("{") && (json.contains("\"reply\"") || json.contains("\"memories\"") || json.contains("\"purchase\"")))
                    throw new AiReplyException(AiReplyException.Kind.STRUCTURE, "记忆回复格式不完整，请重试");
            }
        }
        if (text.isEmpty()) throw new AiReplyException(AiReplyException.Kind.EMPTY, "接口没有返回可显示的回复，请检查模型名称及接口兼容性后重试");
        return new AiTurn(text, new JSONArray(), new JSONArray());
    }
}
