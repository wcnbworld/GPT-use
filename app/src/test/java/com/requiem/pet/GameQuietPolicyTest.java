package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class GameQuietPolicyTest {
    final ForegroundContext.Info game=new ForegroundContext.Info("ready","root","com.example.game","游戏"),home=new ForegroundContext.Info("ready","root","com.example.home","桌面");
    private boolean step(GameQuietPolicy p,long now,ForegroundContext.Info app,boolean gaming){return p.step(now,true,true,true,app,gaming);}
    @Test public void gamesNeedThreeSecondsAndLeavingNeedsFifteen(){GameQuietPolicy p=new GameQuietPolicy();assertFalse(step(p,0,game,true));assertFalse(step(p,2999,game,true));assertTrue(step(p,3000,game,true));assertTrue(step(p,4000,home,false));assertTrue(step(p,18999,home,false));assertFalse(step(p,19000,home,false));}
    @Test public void shortSwitchAndReturnDoNotToggleDnd(){GameQuietPolicy p=new GameQuietPolicy();step(p,0,game,true);step(p,3000,game,true);assertTrue(step(p,4000,home,false));assertTrue(step(p,8000,game,true));assertTrue(step(p,22000,game,true));}
    @Test public void cachedOrUnknownIdentityCannotStartDnd(){GameQuietPolicy p=new GameQuietPolicy();ForegroundContext.Info cached=ForegroundContext.recent(game.packageName,game.label,1);assertFalse(step(p,0,cached,true));assertFalse(step(p,10000,cached,true));assertFalse(step(p,12000,game,true));assertFalse(step(p,14999,game,true));assertTrue(step(p,15000,game,true));}
    @Test public void unknownIdentityIsBoundedAndDoesNotExtendALeaveDeadline(){GameQuietPolicy p=new GameQuietPolicy();step(p,0,game,true);step(p,3000,game,true);assertTrue(step(p,4000,null,false));assertTrue(step(p,33999,null,false));assertFalse(step(p,34000,null,false));p.reset();step(p,40000,game,true);step(p,43000,game,true);step(p,44000,home,false);assertFalse(step(p,59000,null,false));}
    @Test public void lockDisconnectAndDisableResetImmediately(){for(int which=0;which<3;which++){GameQuietPolicy p=new GameQuietPolicy();step(p,0,game,true);step(p,3000,game,true);assertFalse(p.step(4000,which!=0,which!=1,which!=2,game,true));assertFalse(step(p,5000,game,true));}}
    @Test public void changingGameDuringEntryStartsANewConfirmation(){GameQuietPolicy p=new GameQuietPolicy();ForegroundContext.Info other=new ForegroundContext.Info("ready","window","com.example.other","另一游戏");step(p,0,game,true);assertFalse(step(p,2500,other,true));assertFalse(step(p,5499,other,true));assertTrue(step(p,5500,other,true));}

    @Test public void hideAtFirstVerifiedEntryAndRestoreAfterBriefVisit(){
        GameQuietPolicy p=new GameQuietPolicy();
        assertFalse(step(p,0,ForegroundContext.recent(game.packageName,game.label,1),true));
        assertFalse(p.hideCharacter());
        assertFalse(step(p,100,game,true));
        assertTrue(p.hideCharacter());
        step(p,400,null,false);
        assertTrue(p.hideCharacter());
        step(p,700,home,false);
        assertFalse(p.hideCharacter());
    }
    @Test public void stayHiddenDuringGameSwitchAndExitGrace(){
        GameQuietPolicy p=new GameQuietPolicy();
        step(p,0,game,true);
        step(p,3000,game,true);
        step(p,3500,home,false);
        assertTrue(p.hideCharacter());
        step(p,4000,game,true);
        assertTrue(p.hideCharacter());
        step(p,5000,home,false);
        step(p,20000,home,false);
        assertFalse(p.hideCharacter());
        step(p,21000,game,true);
        p.reset();
        assertFalse(p.hideCharacter());
    }
}
