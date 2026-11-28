package com.requiem.pet;
import java.util.*;
/** Results append in discovery order: later scan updates never replace or move an earlier photo. */
final class PhotoResultBuffer<T> {
    private final int limit;private final LinkedHashMap<String,T> items=new LinkedHashMap<>();
    PhotoResultBuffer(int limit){if(limit<1)throw new IllegalArgumentException();this.limit=limit;}
    void add(String key,T value){if(items.size()<limit&&!items.containsKey(key))items.put(key,value);}
    List<T> snapshot(){return new ArrayList<>(items.values());}
    boolean full(){return items.size()>=limit;}
}
