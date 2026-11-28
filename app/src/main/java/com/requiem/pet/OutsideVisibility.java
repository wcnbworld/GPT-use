package com.requiem.pet;
/** A retained camera Activity does not keep screen capture blocked after its window is hidden. */
final class OutsideVisibility {
    private Object owner;
    synchronized boolean show(Object activity){if(owner==activity)return false;owner=activity;return true;}
    synchronized boolean hide(Object activity){if(owner!=activity)return false;owner=null;return true;}
    synchronized boolean active(){return owner!=null;}
}
