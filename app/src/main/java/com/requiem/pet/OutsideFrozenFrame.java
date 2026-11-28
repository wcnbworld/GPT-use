package com.requiem.pet;
/** One activity-local still, with generation checks against late encoders. Never persisted. */
final class OutsideFrozenFrame {
 private int generation;private boolean present,preparing,front;private String data;
 synchronized int begin(boolean hasFrame,boolean front){generation++;present=hasFrame;preparing=hasFrame;this.front=front;data=null;return generation;}
 synchronized void ready(int ticket,String jpeg){if(ticket!=generation||!present)return;preparing=false;data=jpeg==null||jpeg.isEmpty()?null:jpeg;}
 synchronized void clear(){generation++;present=false;preparing=false;data=null;}
 synchronized int token(){return generation;}
 synchronized boolean current(int ticket){return present&&ticket==generation;}
 synchronized boolean present(){return present;}
 synchronized boolean preparing(){return preparing;}
 synchronized String data(){return data;}
 synchronized boolean front(){return front;}
}
