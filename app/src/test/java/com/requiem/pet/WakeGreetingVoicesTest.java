package com.requiem.pet;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class WakeGreetingVoicesTest {
 @Test public void installedOfflineChinesePreventsDependingOnMissingOnlineVoice(){assertEquals("local",WakeGreetingVoices.choose(Arrays.asList(new WakeGreetingVoices.Choice("missing","zh","CN",false,false),new WakeGreetingVoices.Choice("default","zh","CN",true,true),new WakeGreetingVoices.Choice("local","zh","CN",false,true)),"default"));}
 @Test public void languageMustBeChineseAndMissingPackagesNeverSelected(){assertEquals("",WakeGreetingVoices.choose(Arrays.asList(new WakeGreetingVoices.Choice("en","en","US",false,true),new WakeGreetingVoices.Choice("missing","zh","CN",false,false)),"en"));}
 @Test public void installedDefaultChineseVoiceIsPreservedAmongEquivalentChoices(){assertEquals("default",WakeGreetingVoices.choose(Arrays.asList(new WakeGreetingVoices.Choice("other","zh","CN",false,true),new WakeGreetingVoices.Choice("default","zh","CN",false,true)),"default"));}
 @Test public void installedNetworkChineseIsAllowedIfNoOfflineChineseExists(){assertEquals("network",WakeGreetingVoices.choose(Arrays.asList(new WakeGreetingVoices.Choice("network","zh","CN",true,true)),""));}
}
