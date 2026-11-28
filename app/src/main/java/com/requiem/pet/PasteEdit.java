package com.requiem.pet;
/** Paste is an edit only: preserve selection semantics and never silently truncate text. */
final class PasteEdit {
 final int start,end;final String text;
 private PasteEdit(int start,int end,String text){this.start=start;this.end=end;this.text=text;}
 static PasteEdit prepare(int length,int start,int end,String text,int limit){
  if(text==null||text.isEmpty())throw new IllegalArgumentException("剪贴板中没有可粘贴的文字");
  if(start<0||end<0)start=end=length;
  int a=Math.max(0,Math.min(length,Math.min(start,end))),b=Math.max(a,Math.min(length,Math.max(start,end)));
  if((long)length-(b-a)+text.length()>limit)throw new IllegalArgumentException("粘贴后超过"+limit+"字，原内容未改动；请缩短后再粘贴");
  return new PasteEdit(a,b,text);
 }
}
