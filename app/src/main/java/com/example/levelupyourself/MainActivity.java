package com.example.levelupyourself;

import androidx.appcompat.app.AppCompatActivity;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;

public class MainActivity extends AppCompatActivity {
    // aici luam culorile exacte din human_mask.png (ARGB)
    private static final int MASK_HEAD   = 0xFFFF0000; // #FF0000
    private static final int MASK_ARMS   = 0xFF00FF00; // #00FF00
    private static final int MASK_CHEST  = 0xFF0000FF; // #0000FF
    private static final int MASK_ABS    = 0xFFFFFF00; // #FFFF00 (Diet)
    private static final int MASK_LEGS   = 0xFF00FFFF; // #00FFFF

    private android.graphics.Bitmap maskBitmap;

    // touch->bitmap (pentru ImageView cu scaleType=fitCenter)
    private static android.graphics.PointF viewToBitmap(ImageView iv, float x, float y, android.graphics.Bitmap bm) {
        float vw = iv.getWidth(), vh = iv.getHeight();
        float bw = bm.getWidth(), bh = bm.getHeight();
        float scale = Math.min(vw / bw, vh / bh);
        float dx = (vw - bw * scale) / 2f;
        float dy = (vh - bh * scale) / 2f;
        return new android.graphics.PointF((x - dx) / scale, (y - dy) / scale);
    }

    // helper: +1 la zonă, salvează și actualizează labelul
    private void incrementZone(SharedPreferences prefs, String key, TextView label, String prefix) {
        int p = prefs.getInt(key, 0);
        p = (p < 100) ? p + 1 : 0;
        prefs.edit().putInt(key, p).apply();
        label.setText(prefix + p + "/100");
    }
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        //incarcam masca
        maskBitmap = android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.human_mask);

//Căutăm în layout (activity_main.xml) imaginea cu id-ul bookView (cartea) și o legăm în cod ca obiect ImageView.
        ImageView bookView = findViewById(R.id.bookView);
//Căutăm textul bookLabel (care arată progresul cărții) și îl legăm în cod ca obiect TextView.
        TextView bookLabel = findViewById(R.id.bookLabel);
        TextView  armsLabel = findViewById(R.id.armsLabel);   // NEW
        TextView  chestLabel= findViewById(R.id.chestLabel);  // NEW
        TextView  legsLabel = findViewById(R.id.legsLabel);   // NEW
        TextView  dietLabel = findViewById(R.id.dietLabel);   // NEW (Abs/Diet)

        // NEW: referințe pentru HEAD
        ImageView bodyView  = findViewById(R.id.bodyView);   // vom folosi click pe body (deocamdată capul)
        TextView  headLabel = findViewById(R.id.headLabel);


// SharedPreferences - Deschidem un fișier de stocare locală (pe telefon), numit "levelup_prefs".
//În el vom salva progresul ca să nu se piardă după ce închidem aplicația.
// MODE_PRIVATE înseamnă că datele sunt vizibile doar pentru aplicația ta.
        SharedPreferences prefs = getSharedPreferences("levelup_prefs", MODE_PRIVATE);
        //Citim progresul deja salvat pentru carte (book_progress).
        //Dacă nu există încă (prima rulare), va fi 0 (valoarea implicită).
        int bookProgress = prefs.getInt("book_progress", 0);
        // NEW: Head – afișare inițială
        int headProgress = prefs.getInt("head_progress", 0);



// afișare inițială - Actualizăm textul să arate progresul curent: de exemplu "Book: 12/100".
        bookLabel.setText("Book lvl: " + bookProgress + "/100");
        headLabel.setText("Head lvl: " + headProgress + "/100");
        armsLabel.setText("Arms lvl: "   + prefs.getInt("arms_progress",   0) + "/100");
        chestLabel.setText("Chest lvl: " + prefs.getInt("chest_progress",  0) + "/100");
        legsLabel.setText("Legs lvl: "   + prefs.getInt("legs_progress",   0) + "/100");
        dietLabel.setText("Diet lvl: "   + prefs.getInt("diet_progress",   0) + "/100");
// logica click simplă -Punem un listener: ce se întâmplă când utilizatorul dă click/tap pe imaginea cărții.
        bookView.setOnClickListener(v -> {
            //La fiecare click citim din nou progresul curent (poate s-a schimbat între timp).
            int p = prefs.getInt("book_progress", 0);
//Dacă progresul e sub 100 → crește cu 1.
//Dacă a ajuns la 100 → îl resetăm la 0 (deocamdată).
            if (p < 100) {
                p += 1; // +1 la fiecare click
            } else {
                p = 0; // dacă vrei să reseteze când ajunge la 100
            }


            // salvare Salvăm noua valoare în SharedPreferences, ca să rămână și după ce închidem aplicația.
            prefs.edit().putInt("book_progress", p).apply();

            // afișare - Actualizăm textul să afișeze progresul nou.
            bookLabel.setText("Book lvl: " + p + "/100");
        });
// NEW: Head – click simplu  limităm DOAR la cap)
        bodyView.setOnTouchListener((v, e) -> {
            if (e.getAction() != android.view.MotionEvent.ACTION_UP) return true;

            // coordonate în bitmap-ul măștii
            android.graphics.PointF p = viewToBitmap(bodyView, e.getX(), e.getY(), maskBitmap);
            int ix = Math.round(p.x), iy = Math.round(p.y);
            if (ix < 0 || iy < 0 || ix >= maskBitmap.getWidth() || iy >= maskBitmap.getHeight()) return true;

            int color = maskBitmap.getPixel(ix, iy) | 0xFF000000; // normalizează opacitatea

            if (color == MASK_HEAD) {
                incrementZone(prefs, "head_progress", headLabel, "Head lvl: ");
            } else if (color == MASK_ARMS) {
                incrementZone(prefs, "arms_progress", armsLabel, "Arms lvl: ");
            } else if (color == MASK_CHEST) {
                incrementZone(prefs, "chest_progress", chestLabel, "Chest lvl: ");
            } else if (color == MASK_ABS) {
                incrementZone(prefs, "diet_progress",  dietLabel,  "Diet lvl: ");
            } else if (color == MASK_LEGS) {
                incrementZone(prefs, "legs_progress", legsLabel, "Legs lvl: ");
            }
            return true;
        });

    }
}