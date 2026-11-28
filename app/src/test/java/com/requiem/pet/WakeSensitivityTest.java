package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class WakeSensitivityTest {
 @Test public void sensitivityIncreasesKeywordBiasAndLowersAcceptanceThreshold(){WakeSensitivity a=WakeSensitivity.of("careful"),b=WakeSensitivity.of("balanced"),c=WakeSensitivity.of("sensitive");assertTrue(a.score<b.score&&b.score<c.score);assertTrue(a.threshold>b.threshold&&b.threshold>c.threshold);assertEquals(1,b.trailingBlanks);assertEquals(1,c.trailingBlanks);assertEquals(2,a.trailingBlanks);}
 @Test(expected=IllegalArgumentException.class) public void invalidValueCannotSilentlyChangeModel(){WakeSensitivity.of("unknown");}
}
