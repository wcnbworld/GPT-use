package com.requiem.pet;
import org.json.*;
/** Only exception types and code locations; never exception messages or thread names. */
final class CrashRecord {
 static JSONObject describe(Throwable failure){JSONArray causes=new JSONArray();for(int n=0;failure!=null&&n<3;n++,failure=failure.getCause()){
  JSONArray frames=new JSONArray();StackTraceElement[] stack=failure.getStackTrace();for(int i=0;i<Math.min(12,stack.length);i++){StackTraceElement at=stack[i];frames.put(JsonData.object("class",at.getClassName(),"method",at.getMethodName(),"file",at.getFileName(),"line",at.getLineNumber()));}
  causes.put(JsonData.object("type",failure.getClass().getName(),"frames",frames));
 }return JsonData.object("causes",causes);}
}
