package com.example.cameraapk;

/**
 * نسخة مخففة ترجع true دائماً مع الحفاظ على واجهة الاستدعاء.
 */
final class RealFace {

    private RealFace() {
    }

    static boolean looksReal(int[] p, int w, int h, float[] points) {
        return true;
    }
}
