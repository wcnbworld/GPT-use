package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class ActionScaleTest {
 @Test public void defaultKeepsOriginalWindow(){assertEquals(128,ActionScale.viewport(128,100));}
 @Test public void enlargedArtHasSpaceInsteadOfClipping(){assertEquals(192,ActionScale.viewport(128,150));assertEquals(256,ActionScale.viewport(128,200));}
 @Test public void smallerArtKeepsItsAnchorWindow(){assertEquals(128,ActionScale.viewport(128,50));}
 @Test public void resizePreservesWindowCenter(){assertEquals(68,ActionScale.centeredOrigin(100,128,192));}
 @Test public void rejectsOutOfRange(){for(int n:new int[]{0,49,201})try{ActionScale.require(n);fail();}catch(IllegalArgumentException expected){}}
 @Test public void legacyActionDefaultsToOneHundred()throws Exception{org.json.JSONObject row=new org.json.JSONObject().put("id","idle").put("name","待机").put("trigger","manual").put("probability",100).put("holdMs",1000).put("fps",8).put("durationMs",4500);assertEquals(100,ActionRules.validate(row).getInt("scalePercent"));row.put("scalePercent",125);assertEquals(125,ActionRules.validate(row).getInt("scalePercent"));}
 @Test public void retainedMaterialKeepsItsPackWhenSelectionChanges(){assertEquals("q",ActionScale.sourcePack(true,"q","normal"));assertEquals("normal",ActionScale.sourcePack(true,"normal","q"));}
 @Test public void sampleNeverInheritsAnImportedActionsPercent(){assertEquals(100,ActionScale.displayed(false,175));assertEquals("normal",ActionScale.sourcePack(false,"q","normal"));}
 @Test public void visibleMaterialUsesItsOwnPercent(){assertEquals(100,ActionScale.displayed(true,100));assertEquals(175,ActionScale.displayed(true,175));}
}


