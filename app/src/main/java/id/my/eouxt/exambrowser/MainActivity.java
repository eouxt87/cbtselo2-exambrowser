package id.my.eouxt.exambrowser;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private static final String EXAM_URL = "https://eouxt.my.id/cbtselo2";
    private static final String ALLOWED_HOST = "eouxt.my.id";
    private static final String CUSTOM_USER_AGENT = "ExamBrowserCBTSelo2/1.0";
    private static final String EXIT_PASSWORD = "12345678";

    private WebView webView;
    private FrameLayout splashOverlay;
    private boolean splashDismissed = false;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout rootLayout = new FrameLayout(this);

        webView = new WebView(this);
        rootLayout.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // Tombol Close App di pojok kanan atas
        Button btnCloseApp = new Button(this);
        btnCloseApp.setText("Close App");
        btnCloseApp.setTextSize(12);
        btnCloseApp.setTextColor(Color.WHITE);
        btnCloseApp.setBackgroundColor(Color.parseColor("#CC991B1B"));
        btnCloseApp.setPadding(24, 12, 24, 12);
        btnCloseApp.setAllCaps(false);

        FrameLayout.LayoutParams btnParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
        );
        btnParams.gravity = Gravity.TOP | Gravity.END;
        btnParams.topMargin = 20;
        btnParams.rightMargin = 20;
        btnCloseApp.setOnClickListener(v -> showExitPasswordDialog());
        rootLayout.addView(btnCloseApp, btnParams);

        // Splash screen overlay memakai drawable/splash_logo.png
        splashOverlay = new FrameLayout(this);
        splashOverlay.setBackgroundColor(Color.parseColor("#0F172A"));

        ImageView splashLogo = new ImageView(this);
        splashLogo.setImageResource(R.drawable.splash_logo);
        splashLogo.setAdjustViewBounds(true);
        splashLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);

        FrameLayout.LayoutParams logoParams = new FrameLayout.LayoutParams(420, 420);
        logoParams.gravity = Gravity.CENTER;
        splashOverlay.addView(splashLogo, logoParams);

        rootLayout.addView(splashOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        setContentView(rootLayout);

        hideSystemUI();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setUserAgentString(settings.getUserAgentString() + " " + CUSTOM_USER_AGENT);

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String host = request.getUrl().getHost();
                if (host != null && host.endsWith(ALLOWED_HOST)) {
                    return false;
                }
                Toast.makeText(MainActivity.this,
                        "Akses ke halaman luar diblokir selama ujian.",
                        Toast.LENGTH_SHORT).show();
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                dismissSplashDelayed(600);
            }
        });

        // Fallback agar splash tidak nyangkut jika jaringan lambat
        new Handler(Looper.getMainLooper()).postDelayed(() -> dismissSplashDelayed(0), 3500);

        webView.loadUrl(EXAM_URL);

        try {
            startLockTask();
        } catch (Exception ignored) {
        }
    }

    private void dismissSplashDelayed(long delayMs) {
        if (splashDismissed || splashOverlay == null) {
            return;
        }
        splashDismissed = true;
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (splashOverlay != null) {
                splashOverlay.setVisibility(View.GONE);
            }
        }, delayMs);
    }

    private void showExitPasswordDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("Masukkan password");
        input.setPadding(48, 32, 48, 32);

        new AlertDialog.Builder(this)
                .setTitle("Logout / Close App")
                .setMessage("Masukkan password untuk keluar dari aplikasi.")
                .setView(input)
                .setPositiveButton("Keluar", (dialog, which) -> {
                    String enteredPassword = input.getText().toString();
                    if (EXIT_PASSWORD.equals(enteredPassword)) {
                        try {
                            stopLockTask();
                        } catch (Exception ignored) {
                        }
                        finishAffinity();
                    } else {
                        Toast.makeText(MainActivity.this,
                                "Password salah!", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUI();
        } else {
            Toast.makeText(this,
                    "Peringatan: Jangan tinggalkan halaman ujian!",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void hideSystemUI() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                );
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            );
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            Toast.makeText(this,
                    "Gunakan tombol Close App untuk keluar.",
                    Toast.LENGTH_SHORT).show();
        }
    }
}
