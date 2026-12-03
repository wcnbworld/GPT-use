package com.requiem.pet;
import android.content.Context;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;
final class ScrollableBubble extends ScrollView {
 private final TextView text;private final LinearLayout body;private final BubbleTouch touch=new BubbleTouch();private final int slop;private int maxHeight=160;
 private boolean fixedViewport;
 Consumer<Boolean> interaction;
 ScrollableBubble(Context context){super(context);text=new TextView(context);text.setTextSize(14);text.setSingleLine(false);text.setMaxLines(Integer.MAX_VALUE);text.setEllipsize(null);text.setHorizontallyScrolling(false);text.setTextColor(PetTheme.INK);text.setClickable(false);text.setFocusable(false);body=new LinearLayout(context);body.setOrientation(LinearLayout.VERTICAL);body.addView(text);addView(body,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));setFillViewport(false);setVerticalScrollBarEnabled(true);slop=ViewConfiguration.get(context).getScaledTouchSlop();}
 void useFixedViewport(){
     fixedViewport=true;
     setFillViewport(true);
     body.setGravity(Gravity.CENTER_VERTICAL);
 }
 void addAction(String title,Runnable action){Button button=new Button(getContext());button.setText(title);button.setTextSize(14);button.setOnClickListener(view->action.run());body.addView(button,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));}
 void setText(String value){text.setText(value);scrollTo(0,0);}
 void updateText(String value){int previous=getScrollY();boolean follow=body.getHeight()-previous-getHeight()<24;text.setText(value);post(()->scrollTo(0,follow?Math.max(0,body.getHeight()-getHeight()):previous));}
 void limitHeight(int height){maxHeight=Math.max(1,height);requestLayout();}
 @Override protected void onMeasure(int width, int height) {
     // The desktop layout supplies the viewport height. Only small bubbles wrap to their content.
     if (fixedViewport && MeasureSpec.getMode(height) == MeasureSpec.EXACTLY) {
         super.onMeasure(width, height);
         return;
     }
     int viewportHeight = Math.min(maxHeight, MeasureSpec.getSize(height));
     super.onMeasure(width, MeasureSpec.makeMeasureSpec(viewportHeight, MeasureSpec.AT_MOST));
 }
 @Override public boolean onTouchEvent(MotionEvent event){int action=event.getActionMasked();if(action==MotionEvent.ACTION_DOWN){touch.down(event.getX(),event.getY(),event.getEventTime());if(interaction!=null)interaction.accept(true);}else if(action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_UP)touch.move(event.getX(),event.getY(),slop);
 boolean handled=super.onTouchEvent(event);
 if(action==MotionEvent.ACTION_UP){if(interaction!=null)interaction.accept(false);if(touch.tap(event.getEventTime(),ViewConfiguration.getLongPressTimeout()))performClick();}else if(action==MotionEvent.ACTION_CANCEL){if(interaction!=null)interaction.accept(false);}return handled;
 }
 @Override public boolean performClick(){return super.performClick();}
}
