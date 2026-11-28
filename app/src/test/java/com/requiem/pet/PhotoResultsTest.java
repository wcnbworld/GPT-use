package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class PhotoResultsTest {
 @Test public void laterResultsAppendWithoutMovingOldPhotos(){PhotoResultBuffer<String> b=new PhotoResultBuffer<>(3);b.add("a","old");List<String> first=b.snapshot();b.add("b","new");b.add("a","replacement");assertEquals(Arrays.asList("old","new"),b.snapshot());assertEquals(Collections.singletonList("old"),first);}
 @Test public void boundedResultsKeepEarliest(){PhotoResultBuffer<String> b=new PhotoResultBuffer<>(2);b.add("a","first");b.add("b","second");b.add("c","third");assertTrue(b.full());assertEquals(Arrays.asList("first","second"),b.snapshot());}
 @Test public void newSearchDoesNotReplaceOldGroup(){PhotoSearchHistory<String> h=new PhotoSearchHistory<>(3);h.add("cats");h.add("people");assertEquals("people",h.current());h.move(-1);assertEquals("cats",h.current());h.move(-9);assertEquals("cats",h.current());h.move(9);assertEquals("people",h.current());}
 @Test public void historyEvictsOnlyOldestAndSelectsNew(){PhotoSearchHistory<String> h=new PhotoSearchHistory<>(3);h.add("a");h.add("b");h.add("c");h.add("d");assertEquals(Arrays.asList("b","c","d"),h.all());assertEquals("d",h.current());assertEquals(3,h.position());}
 @Test public void snapshotsAreIndependent(){PhotoSearchHistory<String> h=new PhotoSearchHistory<>(3);h.add("a");h.all().clear();assertEquals("a",h.current());}
 @Test public void dragStaysOnScreen(){assertEquals(0,PhotoWindowBounds.clamp(-20,400,300));assertEquals(100,PhotoWindowBounds.clamp(300,400,300));assertEquals(40,PhotoWindowBounds.clamp(40,400,300));assertEquals(0,PhotoWindowBounds.clamp(20,200,300));}
}
