package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class ScreenAttachmentPolicyTest {
    @Test public void authorisedCaptureCanAttachBeforeTheFirstCachedFrameExists(){assertEquals("",ScreenAttachmentPolicy.reason(true,true,false,false,true));}
    @Test public void selectionCanRequestPermissionWithoutAStartedSession(){assertEquals("",ScreenAttachmentPolicy.selectionReason(true,false,false,true));assertTrue(ScreenAttachmentPolicy.reason(false,true,false,false,true).contains("勾选"));}
    @Test public void privacyAndPermissionFailuresHaveSpecificReasons(){
        assertTrue(ScreenAttachmentPolicy.reason(false,true,false,false,true).contains("授权"));
        assertTrue(ScreenAttachmentPolicy.reason(true,false,false,false,true).contains("锁屏"));
        assertTrue(ScreenAttachmentPolicy.reason(true,true,true,false,true).contains("看看外面"));
        assertTrue(ScreenAttachmentPolicy.reason(true,true,false,true,true).contains("Google"));
        assertTrue(ScreenAttachmentPolicy.reason(true,true,false,false,false).contains("图片输入"));
    }
    @Test public void returningFromCameraReleasesCaptureOnlyAfterTheCameraWindowIsHidden(){
        OutsideVisibility state=new OutsideVisibility();Object camera=new Object();
        assertFalse(state.active());assertTrue(state.show(camera));assertTrue(state.active());
        // onPause stops sampling but the still-visible camera window keeps screen capture blocked.
        assertTrue(state.active());assertTrue(state.hide(camera));assertFalse(state.active());
        assertFalse(state.hide(camera));assertTrue(state.show(camera));assertTrue(state.active());
    }
    @Test public void oldCameraLifecycleCannotClearANewerCameraWindow(){
        OutsideVisibility state=new OutsideVisibility();Object first=new Object(),second=new Object();state.show(first);state.show(second);
        assertFalse(state.hide(first));assertTrue(state.active());assertTrue(state.hide(second));assertFalse(state.active());
    }
}
