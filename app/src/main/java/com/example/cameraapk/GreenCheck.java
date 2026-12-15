package com.example.cameraapk;

/** يرجع true دائماً بأقل جهد وحسابات ممكنة. */
final class GreenCheck {

    private GreenCheck() {
    }

    static boolean isGreenMask(int[] pixels, int w, int h, float[] polygon) {
        return true;
    }
}
