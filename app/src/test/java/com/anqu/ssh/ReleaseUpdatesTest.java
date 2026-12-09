package com.anqu.ssh;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReleaseUpdatesTest {
    @Test public void comparesStableVersionsNumerically() {
        assertTrue(ReleaseUpdates.isNewer("v0.10.0", "0.9.9"));
        assertFalse(ReleaseUpdates.isNewer("v0.3.0", "0.4.0"));
        assertFalse(ReleaseUpdates.isNewer("v0.4.0", "0.4.0"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsPreviewTags() {
        ReleaseUpdates.isNewer("v1.0.0-beta", "0.4.0");
    }
}
