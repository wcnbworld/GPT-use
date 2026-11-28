package com.requiem.pet;
import org.json.*;
import java.util.Random;

/** A walk needs a directional binding and imported frames in the current appearance. */
final class DirectionalWalk {
    static final class Selection {final int direction;final JSONObject rule;Selection(int direction,JSONObject rule){this.direction=direction;this.rule=rule;}}
    private static JSONArray candidates(JSONArray rules,JSONObject counts,int direction){
        String event=direction==0?"walk_left":"walk_right",name=direction==0?"向左走":"向右走";JSONArray result=new JSONArray();
        for(int i=0;i<rules.length();i++){
            JSONObject r=rules.optJSONObject(i);if(r==null)continue;
            boolean match=event.equals(r.optString("trigger"))||("walk".equals(r.optString("trigger"))&&name.equals(r.optString("name").trim()));
            if(match&&counts.optInt(r.optString("id"))>0&&r.optInt("probability")>0)try{result.put(new JSONObject(r.toString()).put("trigger",event));}catch(JSONException ignored){}
        }
        return result;
    }
    static Selection choose(JSONArray rules,JSONObject counts,boolean left,boolean right,int preferred,Random random){
        JSONArray ls=left?candidates(rules,counts,0):new JSONArray(),rs=right?candidates(rules,counts,1):new JSONArray();
        int direction=preferred==0?(ls.length()>0?0:1):(rs.length()>0?1:0);
        JSONObject r=ActionRules.choose(direction==0?ls:rs,direction==0?"walk_left":"walk_right",0,random);
        return r==null?null:new Selection(direction,r);
    }
}
