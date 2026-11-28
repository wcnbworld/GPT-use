package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class SharingRetentionMigrationTest {
    @Test public void upgradePreservesExistingRetentionChoiceRegardlessOfMarker(){
        assertTrue(AutoWatchSettings.retentionAfterUpgrade(false,true));
        assertFalse(AutoWatchSettings.retentionAfterUpgrade(false,false));
        assertTrue(AutoWatchSettings.retentionAfterUpgrade(true,true));
        assertFalse(AutoWatchSettings.retentionAfterUpgrade(true,false));
    }
}
