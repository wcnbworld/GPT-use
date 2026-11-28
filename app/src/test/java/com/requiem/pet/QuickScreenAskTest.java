package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class QuickScreenAskTest {
    @Test public void oneClickAndConsentCanOnlyCaptureOnce(){QuickScreenAsk request=new QuickScreenAsk();String id=request.begin();assertTrue(request.pending());assertFalse(request.claim(id));assertTrue(request.permission(id,true));assertFalse(request.permission(id,true));assertTrue(request.claim(id));assertFalse(request.claim(id));assertFalse(request.pending());}
    @Test public void deniedOrCanceledConsentNeverTurnsIntoALaterScreenshot(){QuickScreenAsk request=new QuickScreenAsk();String denied=request.begin();assertFalse(request.permission(denied,false));assertFalse(request.claim(denied));String closed=request.begin();request.cancel();assertFalse(request.permission(closed,true));assertFalse(request.claim(closed));}
    @Test public void oldPermissionCannotSendAfterReopeningTheWindow(){QuickScreenAsk request=new QuickScreenAsk();String old=request.begin();request.cancel();String next=request.begin();assertNotEquals(old,next);assertFalse(request.permission(old,true));assertFalse(request.claim(old));assertTrue(request.permission(next,true));assertTrue(request.claim(next));}
    @Test public void serviceReplacementCannotReuseAConsentTicket(){String old=new QuickScreenAsk().begin();QuickScreenAsk replacement=new QuickScreenAsk();String current=replacement.begin();assertNotEquals(old,current);assertFalse(replacement.permission(old,true));assertTrue(replacement.permission(current,true));}
    @Test public void defaultCommentIsChatNotAnOperationPurchaseConfirmationOrSearch(){assertEquals(LocalCommand.Kind.CHAT,LocalCommand.classify(QuickScreenAsk.PROMPT));assertFalse(ManualPurchase.matches(QuickScreenAsk.PROMPT));assertFalse(WebSearchPolicy.explicit(QuickScreenAsk.PROMPT));assertTrue(QuickScreenAsk.PROMPT.contains("不要假定已经购买"));}
}
