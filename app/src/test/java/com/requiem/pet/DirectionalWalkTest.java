package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import java.util.Random;
import static org.junit.Assert.*;
public class DirectionalWalkTest {
    private final Random zero=new Random(){@Override public int nextInt(int bound){return 0;}};
    @Test public void noDirectionalFramesMeansNoMovement()throws Exception{
        assertNull(DirectionalWalk.choose(ActionRules.defaults(),new JSONObject(),true,true,0,zero));
        assertNull(DirectionalWalk.choose(ActionRules.defaults(),new JSONObject().put("walk",20),true,true,0,zero));
    }
    @Test public void onlyOneAvailableDirectionIsUsedWithoutBorrowingAnotherPack()throws Exception{
        JSONObject frames=new JSONObject().put("walk_left",5);DirectionalWalk.Selection s=DirectionalWalk.choose(ActionRules.defaults(),frames,true,true,1,zero);
        assertEquals(0,s.direction);assertEquals("walk_left",s.rule.getString("id"));
        assertNull(DirectionalWalk.choose(ActionRules.defaults(),new JSONObject(),true,true,1,zero));
    }
    @Test public void directionsAtScreenBoundaryAreExcluded()throws Exception{
        JSONObject frames=new JSONObject().put("walk_left",5).put("walk_right",5);
        assertEquals(1,DirectionalWalk.choose(ActionRules.defaults(),frames,false,true,0,zero).direction);
        assertNull(DirectionalWalk.choose(ActionRules.defaults(),frames,false,false,0,zero));
    }
    @Test public void disabledAndDeletedActionsDoNotMove()throws Exception{
        JSONArray rules=ActionRules.defaults();for(int i=0;i<rules.length();i++)if("walk_left".equals(rules.getJSONObject(i).getString("id")))rules.getJSONObject(i).put("probability",0);
        assertNull(DirectionalWalk.choose(rules,new JSONObject().put("walk_left",5),true,true,0,zero));
        rules=ActionRules.merge(ActionRules.defaults(),new JSONArray().put("walk_left"));
        assertNull(DirectionalWalk.choose(rules,new JSONObject().put("walk_left",5),true,true,0,zero));
    }
    @Test public void legacyDirectionalNameWorksOnlyWithWalkingTrigger()throws Exception{
        JSONObject r=ActionRules.defaults().getJSONObject(1).put("name","向右走").put("trigger","walk");JSONArray rules=new JSONArray().put(r);
        assertEquals(1,DirectionalWalk.choose(rules,new JSONObject().put("walk",2),true,true,0,zero).direction);
        r.put("trigger","manual");assertNull(DirectionalWalk.choose(rules,new JSONObject().put("walk",2),true,true,0,zero));
    }
}
