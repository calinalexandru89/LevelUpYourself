package com.example.levelupyourself;

import androidx.appcompat.app.AppCompatActivity;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.view.MotionEvent;
import android.widget.ImageView;
import android.widget.TextView;

public class MainActivity extends AppCompatActivity {

    // Culorile EXACT din human_mask.png (ARGB)
    private static final int MASK_HEAD   = 0xFFFF0000; // #FF0000
    private static final int MASK_ARMS   = 0xFF00FF00; // #00FF00
    private static final int MASK_CHEST  = 0xFF0000FF; // #0000FF
    private static final int MASK_ABS    = 0xFFFFFF00; // #FFFF00 (Diet)
    private static final int MASK_LEGS   = 0xFF00FFFF; // #00FFFF

    // Imagini/măști
    private Bitmap maskBitmap;
    private Bitmap headMask, armsMask, chestMask, absMask, legsMask;

    // Bound-uri verticale {minY, maxY} pentru fiecare zonă
    private int[] headBounds, armsBounds, chestBounds, absBounds, legsBounds;

    // View-uri / label-uri
    private ImageView bodyView, bodyFillView, bookView;
    private TextView headLabel, armsLabel, chestLabel, legsLabel, dietLabel, bookLabel;

    // Preferințe
    private SharedPreferences prefs;

    // ----------------- Helpers grafice -----------------

    // Transformare coordonate touch -> coordonate în bitmap (pentru ImageView cu fitCenter)
    private static PointF viewToBitmap(ImageView iv, float x, float y, Bitmap bm) {
        float vw = iv.getWidth(), vh = iv.getHeight();
        float bw = bm.getWidth(), bh = bm.getHeight();
        float scale = Math.min(vw / bw, vh / bh);
        float dx = (vw - bw * scale) / 2f;
        float dy = (vh - bh * scale) / 2f;
        return new PointF((x - dx) / scale, (y - dy) / scale);
    }

    // Creează o mască ARGB: alpha 255 DOAR pe pixeli cu culoarea zonei, 0 pe rest
    private static Bitmap extractZoneMask(Bitmap src, int zoneColor) {
        int w = src.getWidth(), h = src.getHeight();
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            src.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                int c = row[x] | 0xFF000000; // normalizează opacitatea
                out.setPixel(x, y, (c == zoneColor) ? 0xFFFFFFFF : 0x00FFFFFF);
            }
        }
        return out;
    }

    // Bound-uri verticale {minY, maxY} (pixeli cu alpha > 0) din mască
    private static int[] zoneVerticalBounds(Bitmap mask) {
        int w = mask.getWidth(), h = mask.getHeight();
        int minY = h, maxY = -1;
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            mask.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                if ((row[x] >>> 24) != 0) { // are alpha
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                    break; // ajunge o detecție pe linia curentă
                }
            }
        }
        if (maxY < 0) return new int[]{0, 0}; // masca goală
        return new int[]{minY, maxY};
    }

    // Desenează umplerea unei zone de jos în sus, limitată la înălțimea zonei (bounds)
    private static void drawZone(Canvas canvas, Paint paint, Bitmap mask,
                                 int progress /*0..100*/, int w, int[] bounds, int h) {
        if (mask == null || progress <= 0 || bounds == null) return;

        int minY = bounds[0], maxY = bounds[1];
        int zoneH = Math.max(1, maxY - minY + 1);

        // top relativ la înălțimea ZONEI, nu la întregul bitmap
        int fillTop = maxY - Math.round((progress / 100f) * zoneH);

        int save = canvas.saveLayer(null, null);
        // umple numai în zona verticală [fillTop .. maxY]
        canvas.drawRect(0, fillTop, w, maxY + 1, paint);

        Paint clip = new Paint(Paint.ANTI_ALIAS_FLAG);
        clip.setFilterBitmap(true);
        clip.setDither(true);
        clip.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        canvas.drawBitmap(mask, 0, 0, clip);
        clip.setXfermode(null);

        canvas.restoreToCount(save);
    }

    // Randează overlay-ul de umplere (de jos în sus) pentru toate zonele
    private Bitmap renderBodyFill(int head, int arms, int chest, int abs, int legs) {
        int w = maskBitmap.getWidth(), h = maskBitmap.getHeight();
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);

        final int fillColor = 0xCC2ECC71; // verde cu transparență
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(fillColor);

        drawZone(canvas, paint, headMask,  head,  w, headBounds,  h);
        drawZone(canvas, paint, armsMask,  arms,  w, armsBounds,  h);
        drawZone(canvas, paint, chestMask, chest, w, chestBounds, h);
        drawZone(canvas, paint, absMask,   abs,   w, absBounds,   h);
        drawZone(canvas, paint, legsMask,  legs,  w, legsBounds,  h);

        return out;
    }

    // Actualizează overlay-ul de pe corp
    private void updateBodyOverlay() {
        Bitmap bmp = renderBodyFill(
                prefs.getInt("head_progress",  0),
                prefs.getInt("arms_progress",  0),
                prefs.getInt("chest_progress", 0),
                prefs.getInt("diet_progress",  0),
                prefs.getInt("legs_progress",  0)
        );
        bodyFillView.setImageBitmap(bmp);
    }

    // +1 la zonă, salvează, actualizează labelul și overlay-ul
    private void incrementZone(String key, TextView label, String prefix) {
        int p = prefs.getInt(key, 0);
        p = (p < 100) ? p + 1 : 0;
        prefs.edit().putInt(key, p).apply();
        label.setText(prefix + p + "/100");
        updateBodyOverlay();
    }

    // ----------------- Lifecycle -----------------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Views
        bookView     = findViewById(R.id.bookView);
        bookLabel    = findViewById(R.id.bookLabel);
        bodyView     = findViewById(R.id.bodyView);
        bodyFillView = findViewById(R.id.bodyFillView);

        headLabel  = findViewById(R.id.headLabel);
        armsLabel  = findViewById(R.id.armsLabel);
        chestLabel = findViewById(R.id.chestLabel);
        legsLabel  = findViewById(R.id.legsLabel);
        dietLabel  = findViewById(R.id.dietLabel);

        // Prefs
        prefs = getSharedPreferences("levelup_prefs", MODE_PRIVATE);

        // Încarcă masca colorată
        maskBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.human_mask);

        // Creează măștile per zonă
        headMask   = extractZoneMask(maskBitmap, MASK_HEAD);
        armsMask   = extractZoneMask(maskBitmap, MASK_ARMS);
        chestMask  = extractZoneMask(maskBitmap, MASK_CHEST);
        absMask    = extractZoneMask(maskBitmap, MASK_ABS);
        legsMask   = extractZoneMask(maskBitmap, MASK_LEGS);

        // Calculează bound-urile verticale pentru fiecare zonă
        headBounds  = zoneVerticalBounds(headMask);
        armsBounds  = zoneVerticalBounds(armsMask);
        chestBounds = zoneVerticalBounds(chestMask);
        absBounds   = zoneVerticalBounds(absMask);
        legsBounds  = zoneVerticalBounds(legsMask);

        // Afișare inițială label-uri
        bookLabel.setText("Book lvl: "  + prefs.getInt("book_progress",  0) + "/100");
        headLabel.setText("Head lvl: "  + prefs.getInt("head_progress",  0) + "/100");
        armsLabel.setText("Arms lvl: "  + prefs.getInt("arms_progress",  0) + "/100");
        chestLabel.setText("Chest lvl: " + prefs.getInt("chest_progress", 0) + "/100");
        legsLabel.setText("Legs lvl: "  + prefs.getInt("legs_progress",  0) + "/100");
        dietLabel.setText("Diet lvl: "  + prefs.getInt("diet_progress",  0) + "/100");

        // Inițializează umplerea la carte (layer-list + ClipDrawable)
        int bookProgress = prefs.getInt("book_progress", 0);
        Drawable d = bookView.getDrawable();
        if (d instanceof LayerDrawable) {
            Drawable clip = ((LayerDrawable) d).findDrawableByLayerId(R.id.layer_progress);
            if (clip instanceof ClipDrawable) {
                ((ClipDrawable) clip).setLevel(bookProgress * 100); // 0..10000
            }
        }

        // Randează overlay-ul inițial pentru corp
        updateBodyOverlay();

        // Click pe carte
        bookView.setOnClickListener(v -> {
            int p = prefs.getInt("book_progress", 0);
            p = (p < 100) ? (p + 1) : 0;
            prefs.edit().putInt("book_progress", p).apply();
            bookLabel.setText("Book lvl: " + p + "/100");

            Drawable d2 = bookView.getDrawable();
            if (d2 instanceof LayerDrawable) {
                Drawable clip = ((LayerDrawable) d2).findDrawableByLayerId(R.id.layer_progress);
                if (clip instanceof ClipDrawable) {
                    ((ClipDrawable) clip).setLevel(p * 100);
                }
            }
        });

        // Tap pe corp: detectăm zona din mască și incrementăm
        bodyView.setOnTouchListener((v, e) -> {
            if (e.getAction() != MotionEvent.ACTION_UP) return true;

            PointF pt = viewToBitmap(bodyView, e.getX(), e.getY(), maskBitmap);
            int ix = Math.round(pt.x), iy = Math.round(pt.y);
            if (ix < 0 || iy < 0 || ix >= maskBitmap.getWidth() || iy >= maskBitmap.getHeight()) return true;

            int color = maskBitmap.getPixel(ix, iy) | 0xFF000000;

            if (color == MASK_HEAD) {
                incrementZone("head_progress", headLabel, "Head lvl: ");
            } else if (color == MASK_ARMS) {
                incrementZone("arms_progress", armsLabel, "Arms lvl: ");
            } else if (color == MASK_CHEST) {
                incrementZone("chest_progress", chestLabel, "Chest lvl: ");
            } else if (color == MASK_ABS) {
                incrementZone("diet_progress",  dietLabel,  "Diet lvl: ");
            } else if (color == MASK_LEGS) {
                incrementZone("legs_progress", legsLabel, "Legs lvl: ");
            }
            return true;
        });
    }
}
