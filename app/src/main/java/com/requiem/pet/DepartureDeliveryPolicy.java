package com.requiem.pet;
/** A confirmed departure must still be fresh and confidently outside at display time. */
final class DepartureDeliveryPolicy {
 enum State { NONE,EXPIRED,WAIT_LOCATION,WAIT_OUTSIDE,WAIT_UNLOCK,WAIT_OVERLAY,WAIT_QUIET,WAIT_GAME,WAIT_BUSY,WAIT_VOICE,READY }
 static final long PENDING_TTL=10*60*1000L;
 static State evaluate(boolean pending,long pendingAt,long fixStamp,long now,double distance,double accuracy,int radius,boolean unlocked,boolean overlay,boolean quiet,boolean game,boolean busy,boolean voice){
  if(!pending)return State.NONE;
  if(now<pendingAt||now-pendingAt>PENDING_TTL)return State.EXPIRED;
  if(fixStamp<0||now<fixStamp||now-fixStamp>120000)return State.WAIT_LOCATION;
  if(!Double.isFinite(distance)||!Double.isFinite(accuracy)||accuracy<0||accuracy>Math.min(100,radius/2.0)||distance-accuracy<=radius)return State.WAIT_OUTSIDE;
  if(!unlocked)return State.WAIT_UNLOCK;
  if(!overlay)return State.WAIT_OVERLAY;
  if(quiet)return State.WAIT_QUIET;
  if(game)return State.WAIT_GAME;
  if(busy)return State.WAIT_BUSY;
  if(voice)return State.WAIT_VOICE;
  return State.READY;
 }
 static String text(State s){switch(s){
  case EXPIRED:return "本次提醒等待超过十分钟已过期，未记入冷却；返回地点后可重新触发";
  case WAIT_LOCATION:return "已确认离开，等待新鲜定位，避免返回地点后误提醒";
  case WAIT_OUTSIDE:return "位置处于边界不确定区，等待再次确认仍在范围外";
  case WAIT_UNLOCK:return "已确认离开，等待解锁后提醒";
  case WAIT_OVERLAY:return "已确认离开，等待桌宠悬浮恢复";
  case WAIT_QUIET:return "已确认离开，安静陪伴结束后提醒";
  case WAIT_GAME:return "已确认离开，游戏免打扰结束后提醒";
  case WAIT_BUSY:return "已确认离开，等待当前回复结束";
  case WAIT_VOICE:return "已确认离开，等待语音输入结束";
  case READY:return "已确认离开，等待桌宠空闲显示提醒";
  default:return "";
 }}
}
