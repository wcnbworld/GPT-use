package com.requiem.pet;
import java.util.*;
/** A bounded set of independent searches: new results cannot mutate older result containers. */
final class PhotoSearchHistory<T> {
    private final int capacity;private final List<T> items=new ArrayList<>();private int index=-1;
    PhotoSearchHistory(int capacity){this.capacity=capacity;}
    void add(T item){items.add(item);if(items.size()>capacity)items.remove(0);index=items.size()-1;}
    T current(){return index<0?null:items.get(index);}
    void move(int delta){if(!items.isEmpty())index=Math.max(0,Math.min(items.size()-1,index+delta));}
    int position(){return index+1;}int size(){return items.size();}
    List<T> all(){return new ArrayList<>(items);}
}
