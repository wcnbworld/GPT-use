package com.requiem.pet;

/** A visible attached dock window must not wait forever for a resize acknowledgement. */
final class OverlayLayoutRecovery {
 enum Step { READY, WAIT, RETRY, ADOPT_MEASURED, USING_MEASURED }
 private int width=-1,height=-1,adoptedWidth=-1,adoptedHeight=-1;
 private boolean adopted;
 private long mismatchAt=-1,lastRetry=-1;
 Step sample(int requestedWidth,int requestedHeight,int measuredWidth,int measuredHeight,long now){
  if(width!=requestedWidth||height!=requestedHeight){width=requestedWidth;height=requestedHeight;mismatchAt=-1;lastRetry=-1;adopted=false;}
  if(requestedWidth==measuredWidth&&requestedHeight==measuredHeight){mismatchAt=-1;lastRetry=-1;adopted=false;return Step.READY;}
  if(usingMeasured(requestedWidth,requestedHeight,measuredWidth,measuredHeight))return Step.USING_MEASURED;
  if(adopted){adopted=false;mismatchAt=now;lastRetry=-1;}
  if(mismatchAt<0)mismatchAt=now;
  if(now-mismatchAt>=600&&measuredWidth>0&&measuredHeight>0){adopted=true;adoptedWidth=measuredWidth;adoptedHeight=measuredHeight;return Step.ADOPT_MEASURED;}
  if(now-mismatchAt>=200&&(lastRetry<0||now-lastRetry>=200)){lastRetry=now;return Step.RETRY;}
  return Step.WAIT;
 }
 boolean usingMeasured(int w,int h,int measuredW,int measuredH){return adopted&&width==w&&height==h&&adoptedWidth==measuredW&&adoptedHeight==measuredH;}
 void reset(){width=height=adoptedWidth=adoptedHeight=-1;mismatchAt=lastRetry=-1;adopted=false;}
}
