package com.requiem.pet;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class NotificationPolicyTest {
    private boolean allowed(String pkg,boolean enabled,boolean system,Set<String> apps,boolean ongoing,boolean summary,boolean secret){return NotificationPolicy.allowed(pkg,"com.requiem.pet",enabled,system,apps,ongoing,summary,secret);}
    @Test public void onlyExplicitSourcesAreAccepted(){
        Set<String> selected=Collections.singleton("com.example.mail");
        assertTrue(allowed("com.example.mail",true,false,selected,false,false,false));
        assertFalse(allowed("com.example.other",true,true,selected,false,false,false));
        assertTrue(allowed("com.android.systemui",true,true,selected,false,false,false));
        assertFalse(allowed("com.android.systemui",true,false,selected,false,false,false));
    }
    @Test public void privateOngoingGroupedAndOwnNoticesAreExcluded(){
        Set<String> selected=new HashSet<>(Arrays.asList("com.requiem.pet","com.example.mail"));
        assertFalse(allowed("com.requiem.pet",true,true,selected,false,false,false));
        assertFalse(allowed("com.example.mail",false,true,selected,false,false,false));
        assertFalse(allowed("com.example.mail",true,true,selected,true,false,false));
        assertFalse(allowed("com.example.mail",true,true,selected,false,true,false));
        assertFalse(allowed("com.example.mail",true,true,selected,false,false,true));
    }
    @Test public void credentialNoticeCannotRetainCodeOrOriginalTitle(){
        for(String body:Arrays.asList("验证码 937124","Your login code is 937124","OTP 937124","安全码937124","password: 937124")){
            assertTrue(body,NotificationPolicy.sensitive("账户937124",body));
            assertFalse(NotificationPolicy.safeBody("账户937124",body).contains("937124"));
            assertFalse(NotificationPolicy.safeTitle("账户937124",body).contains("937124"));
        }
    }
    @Test public void simpleLocalHandlingRequiresRealSystemSource(){
        assertTrue(NotificationPolicy.simpleSystem("com.android.systemui","电量不足","剩余10%"));
        assertTrue(NotificationPolicy.simpleSystem("com.android.providers.downloads","下载完成","file.pdf"));
        assertFalse(NotificationPolicy.simpleSystem("com.example.mail","下载完成","text"));
        assertFalse(NotificationPolicy.simpleSystem("android","系统消息","需要了解背景"));
    }
    @Test public void changedNoticeSurvivesDedupAndOldKeysExpire(){
        NotificationPolicy p=new NotificationPolicy();
        assertTrue(p.fresh("key","title","one",1000));assertFalse(p.fresh("key","title","one",2000));
        assertTrue(p.fresh("key","title","two",2000));assertTrue(p.fresh("key","title","one",302000));
        p.clear();assertTrue(p.fresh("key","title","one",302001));
    }
    @Test public void capPreservesUnicodeAndRemovesControlCharacters(){assertEquals("你好😀",NotificationPolicy.cap("你好😀再见",3));assertEquals("abc",NotificationPolicy.cap("a\u0000bc",10));}
}
