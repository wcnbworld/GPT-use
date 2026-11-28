package com.requiem.pet;
/** Never attach a retained frame from before our overlay was hidden. */
final class CaptureFramePolicy {
    static boolean fresh(long timestamp,long hiddenAt){return timestamp>0&&timestamp>=hiddenAt;}
}
