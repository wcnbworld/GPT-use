package com.requiem.pet;
import java.util.*;import java.util.function.Consumer;
/** Owns inactive clips only; take transfers ownership back to the renderer. Main-thread confined. */
final class FrameCache<T> {
 private static final class Entry<T>{final T value;final long bytes;Entry(T v,long b){value=v;bytes=b;}}
 private final LinkedHashMap<String,Entry<T>> entries=new LinkedHashMap<>();private final long maximum;private final int count;private final Consumer<T> discard;private long bytes;
 FrameCache(long maximum,int count,Consumer<T> discard){this.maximum=Math.max(0,maximum);this.count=Math.max(0,count);this.discard=discard;}
 T take(String key){Entry<T> e=entries.remove(key);if(e==null)return null;bytes-=e.bytes;return e.value;}
 void put(String key,T value,long weight){if(weight<0||weight>maximum||count==0){discard.accept(value);return;}Entry<T> old=entries.remove(key);if(old!=null){bytes-=old.bytes;if(old.value!=value)discard.accept(old.value);}while(!entries.isEmpty()&&(entries.size()>=count||bytes>maximum-weight)){String first=entries.keySet().iterator().next();Entry<T> e=entries.remove(first);bytes-=e.bytes;discard.accept(e.value);}entries.put(key,new Entry<>(value,weight));bytes+=weight;}
 void clear(){ArrayList<Entry<T>> old=new ArrayList<>(entries.values());entries.clear();bytes=0;for(Entry<T> e:old)discard.accept(e.value);}
 long bytes(){return bytes;}int size(){return entries.size();}
}
