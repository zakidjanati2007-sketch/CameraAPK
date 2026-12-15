package com.example.cameraapk;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/** قناع مقبول: صورته ونقاطه فيها. */
class Mask {

    // النقاط اليدوية: أرقام نقاط الوجه المقابلة لكل ضغطة (العين متوسط نقطتين)
    private static final int[][] KEYS = {
            {33, 133}, {362, 263}, {4}, {61}, {291}, {0}, {17},
            {152}, {10}, {234}, {454}};

    static final String[] KEY_NAMES = {
            "العين على يسار الصورة", "العين على يمين الصورة", "رأس الأنف",
            "طرف الفم الأيسر", "طرف الفم الأيمن", "أعلى الشفة العليا",
            "أسفل الشفة السفلى", "أسفل الذقن", "أعلى الجبهة",
            "حافة الخد الأيسر", "حافة الخد الأيمن"};

    private static final int[] OVAL = {
            10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288,
            397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136,
            172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109};

    private static final int FACE_POINTS = 468;

    final Bitmap image;
    final boolean automatic;
    final float[] texture;
    final short[] triangles;

    /** points: نقاط الوجه (468) إن كان تلقائيا، أو الضغطات بترتيب KEY_NAMES. */
    Mask(Bitmap image, float[] points, boolean automatic) {
        this.image = image;
        this.automatic = automatic;
        this.texture = automatic ? withRing(points) : withFrame(points);
        this.triangles = Delaunay.triangulate(texture);
    }

    /** نقاط الوجه الحي المقابلة لنقاط القناع، من إحداثيات الوجه بالبكسل. */
    float[] target(float[] face) {

        if (automatic) {
            float[] own = new float[FACE_POINTS * 2];
            System.arraycopy(face, 0, own, 0, own.length);
            return withRing(own);
        }

        float[] keys = new float[KEYS.length * 2];

        for (int i = 0; i < KEYS.length; i++) {
            for (int index : KEYS[i]) {
                keys[i * 2] += face[index * 2] / KEYS[i].length;
                keys[i * 2 + 1] += face[index * 2 + 1] / KEYS[i].length;
            }
        }

        return withFrame(keys);
    }

    // حلقة خارج حدود الوجه لتظهر أطراف القناع (قرون، أذنان...)
    private static float[] withRing(float[] face) {

        float cx = 0;
        float cy = 0;

        for (int i : OVAL) {
            cx += face[i * 2] / OVAL.length;
            cy += face[i * 2 + 1] / OVAL.length;
        }

        float[] out = new float[FACE_POINTS * 2 + OVAL.length * 2];
        System.arraycopy(face, 0, out, 0, FACE_POINTS * 2);

        for (int i = 0; i < OVAL.length; i++) {
            out[(FACE_POINTS + i) * 2] = cx + (face[OVAL[i] * 2] - cx) * 1.45f;
            out[(FACE_POINTS + i) * 2 + 1] =
                    cy + (face[OVAL[i] * 2 + 1] - cy) * 1.45f;
        }

        return out;
    }

    // ثماني نقاط حول القناع اليدوي: من الذقن والجبهة والخدين
    private static float[] withFrame(float[] keys) {

        float cx = (keys[14] + keys[16] + keys[18] + keys[20]) / 4;
        float cy = (keys[15] + keys[17] + keys[19] + keys[21]) / 4;
        int[] sides = {8, 10, 7, 9};  // أعلى، يمين، أسفل، يسار

        float[] out = new float[keys.length + 16];
        System.arraycopy(keys, 0, out, 0, keys.length);

        for (int i = 0; i < 4; i++) {
            float ax = keys[sides[i] * 2] - cx;
            float ay = keys[sides[i] * 2 + 1] - cy;
            float bx = keys[sides[(i + 1) % 4] * 2] - cx;
            float by = keys[sides[(i + 1) % 4] * 2 + 1] - cy;
            int at = keys.length + i * 4;

            out[at] = cx + ax * 1.5f;
            out[at + 1] = cy + ay * 1.5f;
            out[at + 2] = cx + (ax + bx) * 1.2f;
            out[at + 3] = cy + (ay + by) * 1.2f;
        }

        return out;
    }

    // ---- الحفظ: يعود القناع عند فتح التطبيق ----

    private static File imageFile(Context context) {
        return new File(context.getFilesDir(), "mask.png");
    }

    private static File pointsFile(Context context) {
        return new File(context.getFilesDir(), "mask.dat");
    }

    void save(Context context) throws IOException {

        try (FileOutputStream out = new FileOutputStream(imageFile(context))) {
            image.compress(Bitmap.CompressFormat.PNG, 100, out);
        }

        try (DataOutputStream out = new DataOutputStream(
                new FileOutputStream(pointsFile(context)))) {
            int count = automatic ? FACE_POINTS * 2 : KEYS.length * 2;
            out.writeBoolean(automatic);

            for (int i = 0; i < count; i++) {
                out.writeFloat(texture[i]);
            }
        }
    }

    static Mask load(Context context) throws IOException {

        if (!imageFile(context).exists() || !pointsFile(context).exists()) {
            return null;
        }

        Bitmap image = BitmapFactory.decodeFile(imageFile(context).getPath());

        try (DataInputStream in = new DataInputStream(
                new FileInputStream(pointsFile(context)))) {
            boolean automatic = in.readBoolean();
            float[] points = new float[
                    automatic ? FACE_POINTS * 2 : KEYS.length * 2];

            for (int i = 0; i < points.length; i++) {
                points[i] = in.readFloat();
            }

            return image == null ? null : new Mask(image, points, automatic);
        }
    }

    static void delete(Context context) {
        imageFile(context).delete();
        pointsFile(context).delete();
    }
}
