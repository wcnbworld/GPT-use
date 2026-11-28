package com.requiem.pet;

import java.util.LinkedHashMap;
import org.json.JSONArray;
import org.json.JSONObject;

final class ChatHistoryPages {
    private ChatHistoryPages() {}

    static JSONArray merge(JSONArray earlier,JSONArray later){
        LinkedHashMap<String,JSONObject> rows=new LinkedHashMap<>();
        for(JSONArray page:new JSONArray[]{earlier,later}){
            for(int i=0;i<page.length();i++){
                JSONObject row=page.optJSONObject(i);
                if(row!=null)rows.put(row.optString("sync_id",row.toString()),row);
            }
        }
        JSONArray ordered=new JSONArray();
        for(JSONObject row:rows.values())ordered.put(row);
        return ordered;
    }

    static String firstArchivedId(JSONArray messages){
        for(int i=0;i<messages.length();i++){
            JSONObject row=messages.optJSONObject(i);
            if(row!=null&&row.optLong("id")>0)return row.optString("sync_id");
        }
        return "";
    }
}
