package com.requiem.pet;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class CloudSessionTest {
    @Test public void LoginAndDriveAuthorizationAreSeparateAndAccountSwitchDropsGrant(){
        CloudSession session=new CloudSession("");assertFalse(session.signedIn());session.login("first@example.test");assertTrue(session.signedIn());assertFalse(session.authorized());
        int epoch=session.begin();assertFalse(session.grant(epoch,session.account(),"not-id-token",Collections.singletonList("openid")));
        assertTrue(session.grant(epoch,session.account(),"access-placeholder",Collections.singletonList(DriveApi.SCOPE)));assertTrue(session.authorized());
        session.login("second@example.test");assertFalse(session.authorized());assertFalse(session.grant(epoch,"first@example.test","late-old-account-token",Collections.singletonList(DriveApi.SCOPE)));
        session.logout();assertFalse(session.signedIn());assertEquals("",session.token());
    }
    @Test public void CancellationAndExpiryRejectLateGrantsButLeaveIdentity(){
        CloudSession session=new CloudSession("saved@example.test");assertTrue(session.signedIn());assertFalse(session.authorized());
        int ticket=session.begin();session.begin();assertFalse(session.grant(ticket,session.account(),"late-token",Collections.singletonList(DriveApi.SCOPE)));
        ticket=session.begin();assertTrue(session.grant(ticket,session.account(),"access-placeholder",Collections.singletonList(DriveApi.SCOPE)));session.clearGrant();
        assertTrue(session.signedIn());assertFalse(session.authorized());assertFalse(session.grant(ticket,session.account(),"old-token",Collections.singletonList(DriveApi.SCOPE)));
    }
    @Test public void pickedFileGrantDoesNotAuthorizeHiddenBackupsAndAccountSwitchRejectsOldGrants(){CloudSession session=new CloudSession("first@example.test");int epoch=session.begin();assertFalse(session.grant(epoch,session.account(),"placeholder",Collections.singletonList(DriveApi.SCOPE),NoteFolder.SCOPE));assertTrue(session.grant(epoch,session.account(),"placeholder",Collections.singletonList(NoteFolder.SCOPE),NoteFolder.SCOPE));assertTrue(session.authorized(NoteFolder.SCOPE));assertFalse(session.authorized());session.login("other@example.test");assertFalse(session.authorized(NoteFolder.SCOPE));assertFalse(session.grant(epoch,"first@example.test","late",Collections.singletonList(NoteFolder.SCOPE),NoteFolder.SCOPE));}
}
