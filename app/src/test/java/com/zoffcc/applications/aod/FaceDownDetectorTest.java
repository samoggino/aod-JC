package com.zoffcc.applications.aod;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Host tests for the thresholds of the face-down detection. */
public class FaceDownDetectorTest
{
    @Test
    public void nearWorksForTwoStateAndDistanceSensors()
    {
        assertTrue(FaceDownDetector.isNear(0f, 5f));
        assertFalse(FaceDownDetector.isNear(5f, 5f));
        assertTrue(FaceDownDetector.isNear(0f, 1f));
        assertFalse(FaceDownDetector.isNear(1f, 1f));
        assertTrue(FaceDownDetector.isNear(2f, 10f));
        assertFalse(FaceDownDetector.isNear(8f, 10f));
    }

    @Test
    public void onlyAPhoneLyingOnItsFaceCounts()
    {
        assertTrue(FaceDownDetector.isFaceDown(-9.81f));
        assertTrue(FaceDownDetector.isFaceDown(-8.5f));   // soft surface, tilted
        assertFalse(FaceDownDetector.isFaceDown(9.81f));  // on its back
        assertFalse(FaceDownDetector.isFaceDown(0f));     // upright in a pocket
        assertFalse(FaceDownDetector.isFaceDown(-5f));
    }
}
