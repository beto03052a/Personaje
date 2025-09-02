package com.example.personaje;

import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.ProgressBar;

import androidx.annotation.DrawableRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;

import java.util.EnumMap;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    enum Cloth { HAT, SHIRT, PANTS }

    /** Estructura por prenda: evita mapas paralelos y repetición. */
    private static class Item {
        final AppCompatButton btn;
        final ProgressBar prog;
        final ImageView layer;
        volatile boolean downloaded = false;
        volatile boolean visible = false;
        volatile boolean downloading = false;
        volatile Thread thread = null;

        Item(AppCompatButton b, ProgressBar p, ImageView l) {
            btn = b; prog = p; layer = l;
        }
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<Cloth, Item> items = new EnumMap<>(Cloth.class);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Wireo de vistas -> Items
        items.put(Cloth.HAT,   new Item(
                findViewById(R.id.btnHat),
                findViewById(R.id.progHat),
                findViewById(R.id.ivHat)
        ));
        items.put(Cloth.SHIRT, new Item(
                findViewById(R.id.btnShirt),
                findViewById(R.id.progShirt),
                findViewById(R.id.ivShirt)
        ));
        items.put(Cloth.PANTS, new Item(
                findViewById(R.id.btnPants),
                findViewById(R.id.progPants),
                findViewById(R.id.ivPants)
        ));

        // Un solo listener para todos
        items.get(Cloth.HAT).btn.setOnClickListener(v ->
                onClothPressed(Cloth.HAT, R.drawable.overlay_hat));
        items.get(Cloth.SHIRT).btn.setOnClickListener(v ->
                onClothPressed(Cloth.SHIRT, R.drawable.overlay_shirt));
        items.get(Cloth.PANTS).btn.setOnClickListener(v ->
                onClothPressed(Cloth.PANTS, R.drawable.overlay_pants));
    }

    private void onClothPressed(Cloth cloth, @DrawableRes int overlayRes) {
        Item it = items.get(cloth);
        if (it == null) return;

        if (it.downloading) return; // evita hilos duplicados

        if (!it.downloaded) {
            startDownload(cloth, overlayRes);
        } else {
            it.visible = !it.visible;
            it.layer.setVisibility(it.visible ? View.VISIBLE : View.GONE);
        }
    }

    /** Un hilo INDEPENDIENTE por prenda; UI se toca con Handler. */
    private void startDownload(Cloth cloth, @DrawableRes int overlayRes) {
        Item it = items.get(cloth);
        if (it == null) return;

        it.downloading = true;
        it.prog.setVisibility(View.VISIBLE);
        it.prog.setProgress(0);
        it.btn.setEnabled(false);

        Thread t = new Thread(() -> {
            try {
                for (int p = 0; p <= 100; p += 5) {
                    if (Thread.currentThread().isInterrupted()) return;
                    final int v = p;
                    ui.post(() -> it.prog.setProgress(v));
                    Thread.sleep(80);
                }
            } catch (InterruptedException e) {
                return;
            }

            ui.post(() -> {
                it.layer.setImageResource(overlayRes);
                applyBoxFor(cloth, it.layer); // opcional: posición inicial
                it.layer.setVisibility(View.VISIBLE);
                it.downloaded = true;
                it.visible = true;
                it.downloading = false;

                it.prog.setVisibility(View.GONE);
                it.btn.setEnabled(true);
                markButtonAsReady(it.btn);
            });
        }, "ClothDownload-" + cloth.name());

        it.thread = t;
        t.start();
    }

    private void markButtonAsReady(AppCompatButton btn) {
        btn.setBackgroundResource(R.drawable.btn_pill_earth);
        btn.setBackgroundTintList(null);
        CharSequence txt = btn.getText();
        if (txt == null || !txt.toString().endsWith(" ✓")) {
            btn.setText((txt == null ? "" : txt) + " ✓");
        }
    }

    /** Posicionamiento por porcentajes  */
    private void fitOverlayToBox(ImageView iv, float leftPct, float topPct, float rightPct, float bottomPct) {
        iv.setScaleType(ImageView.ScaleType.MATRIX);
        iv.post(() -> {
            ViewParent p = iv.getParent();
            if (!(p instanceof View)) return;
            float W = ((View) p).getWidth();
            float H = ((View) p).getHeight();

            float dstL = leftPct  * W;
            float dstT = topPct   * H;
            float dstR = rightPct * W;
            float dstB = bottomPct* H;

            Drawable d = iv.getDrawable();
            if (d == null) return;
            float srcW = d.getIntrinsicWidth();
            float srcH = d.getIntrinsicHeight();

            Matrix m = new Matrix();
            m.setScale((dstR - dstL) / srcW, (dstB - dstT) / srcH);
            m.postTranslate(dstL, dstT);
            iv.setImageMatrix(m);
        });
    }

    private void applyBoxFor(Cloth cloth, ImageView iv) {
        switch (cloth) {
            case HAT:   fitOverlayToBox(iv, 0.28f, 0.05f, 0.72f, 0.18f); break;
            case SHIRT: fitOverlayToBox(iv, 0.18f, 0.22f, 0.82f, 0.52f); break;
            case PANTS: fitOverlayToBox(iv, 0.20f, 0.50f, 0.80f, 0.75f); break;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Interrumpimos hilos activos por prenda
        for (Item it : items.values()) {
            Thread t = it.thread;
            if (t != null && t.isAlive()) t.interrupt();
        }
    }
}
