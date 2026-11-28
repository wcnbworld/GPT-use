package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class CapabilityCheckTest {
    private String status(JSONArray rows,String id)throws Exception{for(int i=0;i<rows.length();i++)if(rows.getJSONObject(i).getString("id").equals(id))return rows.getJSONObject(i).getString("status");throw new AssertionError(id);}
    @Test public void configuredIsNotTestedAndAuthorizationIsNotConnection()throws Exception{
        JSONObject root=JsonData.object("phoneControl",JsonData.object("authorized",true,"enabled",false),"ai",JsonData.object("config",JsonData.object("hasKey",true),"watchConfig",JsonData.object("hasKey",false),"screenActive",true,"screenReady",false));
        JSONArray rows=CapabilityCheck.rows(root,new JSONObject());assertTrue(status(rows,"phone").contains("尚未连接"));assertTrue(status(rows,"daily").contains("尚未实测"));assertTrue(status(rows,"watch").contains("尚未保存"));assertTrue(status(rows,"screen").contains("等待"));
    }
    @Test public void staleProbeDoesNotHideCurrentDisabledStateOrExposePrivateSnapshotFields()throws Exception{
        JSONObject root=JsonData.object("ai",JsonData.object("config",JsonData.object("hasKey",false,"key","PRIVATE_KEY"),"messages",new JSONArray().put("PRIVATE_CHAT"),"screenActive",false));
        JSONArray rows=CapabilityCheck.rows(root,JsonData.object("daily","上次成功","screen","上次成功"));
        assertTrue(status(rows,"daily").contains("尚未保存"));assertTrue(status(rows,"screen").startsWith("尚未开启"));assertFalse(rows.toString().contains("PRIVATE_"));
    }
}
