package id.my.eouxt.exambrowser;

import android.Manifest;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class MainActivity extends AppCompatActivity {

    private static final String EXAM_URL = "https://eouxt.my.id/cbtselo2";
    private static final String ALLOWED_HOST = "eouxt.my.id";
    private static final String CUSTOM_USER_AGENT = "ExamBrowserCBTSelo2/1.0";
    private static final String EXIT_PASSWORD = "12345678";

    // Pengaturan animasi splash screen
    private static final String TYPING_TEXT = "UPT SD NEGERI SELOGABUS 2";
    private static final long LOGO_ZOOM_IN_DURATION_MS = 1000;
    private static final long TYPING_CHAR_DELAY_MS = 80;
    private static final long NEON_HOLD_DURATION_MS = 1900;
    private static final long FADE_OUT_TO_MAIN_MS = 750;

    private WebView webView;
    private FrameLayout splashOverlay;
    private ParticleBackgroundView particleView;
    private ImageView splashLogo;
    private TextView typingTextView;
    private View neonLine;
    private ValueAnimator neonAnimator;
    private ValueAnimator floatAnimator;
    private boolean splashDismissed = false;
    private boolean isCapturingMedia = false;

    private final Handler typingHandler = new Handler(Looper.getMainLooper());
    private int typingIndex = 0;

    private PermissionRequest pendingPermissionRequest;
    private ValueCallback<Uri[]> filePathCallback;
    private Uri cameraPhotoUri;

    private final ActivityResultLauncher<String> requestCameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (pendingPermissionRequest != null) {
                    if (isGranted) {
                        pendingPermissionRequest.grant(pendingPermissionRequest.getResources());
                    } else {
                        pendingPermissionRequest.deny();
                    }
                    pendingPermissionRequest = null;
                }
                if (!isGranted) {
                    Toast.makeText(this, "Izin kamera ditolak.", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<Intent> fileChooserLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Uri[] results = null;
                if (filePathCallback != null) {
                    if (result.getResultCode() == RESULT_OK) {
                        Intent data = result.getData();
                        if (data != null && data.getData() != null) {
                            results = new Uri[]{data.getData()};
                        } else if (cameraPhotoUri != null) {
                            results = new Uri[]{cameraPhotoUri};
                        }
                    }
                    filePathCallback.onReceiveValue(results);
                    filePathCallback = null;
                }
                cameraPhotoUri = null;
                isCapturingMedia = false;
                enterKioskMode();
            });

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

        // Tombol Close App persegi (X) di kanan atas
        final int BTN_SIZE_DP = 36;
        final int TOP_MARGIN_DP = 10;
        final int RIGHT_MARGIN_DP = 10;

        int sizePx = dp(BTN_SIZE_DP);
        int topPx = dp(TOP_MARGIN_DP);
        int rightPx = dp(RIGHT_MARGIN_DP);

        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setShape(GradientDrawable.RECTANGLE);
        btnBg.setColor(Color.parseColor("#E6991B1B"));
        btnBg.setCornerRadius(dp(4));

        Button btnCloseApp = new Button(this);
        btnCloseApp.setText("✕");
        btnCloseApp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btnCloseApp.setTextColor(Color.WHITE);
        btnCloseApp.setBackground(btnBg);
        btnCloseApp.setPadding(0, 0, 0, 0);
        btnCloseApp.setMinWidth(0);
        btnCloseApp.setMinimumWidth(0);
        btnCloseApp.setMinHeight(0);
        btnCloseApp.setMinimumHeight(0);
        btnCloseApp.setIncludeFontPadding(false);
        btnCloseApp.setGravity(Gravity.CENTER);
        btnCloseApp.setAllCaps(false);

        FrameLayout.LayoutParams btnParams = new FrameLayout.LayoutParams(sizePx, sizePx);
        btnParams.gravity = Gravity.TOP | Gravity.END;
        btnParams.topMargin = topPx;
        btnParams.rightMargin = rightPx;
        btnCloseApp.setOnClickListener(v -> showExitPasswordDialog());
        rootLayout.addView(btnCloseApp, btnParams);

        // Splash screen kreatif (Gradien + Partikel cahaya + Logo bersih + Teks mengetik + Neon + Fade-out)
        splashOverlay = new FrameLayout(this);
        GradientDrawable bgGradient = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        Color.parseColor("#020617"),
                        Color.parseColor("#0F172A"),
                        Color.parseColor("#1E293B")
                }
        );
        splashOverlay.setBackground(bgGradient);

        // Lapisan partikel cahaya lembut melayang
        particleView = new ParticleBackgroundView(this);
        splashOverlay.addView(particleView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        LinearLayout centerContainer = new LinearLayout(this);
        centerContainer.setOrientation(LinearLayout.VERTICAL);
        centerContainer.setGravity(Gravity.CENTER_HORIZONTAL);
        centerContainer.setPadding(dp(24), dp(24), dp(24), dp(24));

        // Logo saja (tanpa border lingkaran)
        splashLogo = new ImageView(this);
        splashLogo.setImageResource(R.drawable.logo);
        splashLogo.setAdjustViewBounds(true);
        splashLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);

        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(dp(165), dp(165));
        logoParams.gravity = Gravity.CENTER_HORIZONTAL;
        centerContainer.addView(splashLogo, logoParams);

        // Teks animasi mengetik di bawah logo
        typingTextView = new TextView(this);
        typingTextView.setText("");
        typingTextView.setTextColor(Color.parseColor("#E2E8F0"));
        typingTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        typingTextView.setTypeface(Typeface.DEFAULT_BOLD);
        typingTextView.setGravity(Gravity.CENTER);
        typingTextView.setLetterSpacing(0.06f);
        typingTextView.setLayerType(View.LAYER_TYPE_SOFTWARE, null);

        LinearLayout.LayoutParams typingParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        typingParams.topMargin = dp(22);
        centerContainer.addView(typingTextView, typingParams);

        // Garis aksen neon cyan tipis di bawah teks
        neonLine = new View(this);
        GradientDrawable lineDrawable = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{
                        Color.TRANSPARENT,
                        Color.parseColor("#00E5FF"),
                        Color.parseColor("#38BDF8"),
                        Color.parseColor("#00E5FF"),
                        Color.TRANSPARENT
                }
        );
        lineDrawable.setCornerRadius(dp(2));
        neonLine.setBackground(lineDrawable);
        neonLine.setScaleX(0f);
        neonLine.setAlpha(0f);

        LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(dp(220), dp(3));
        lineParams.topMargin = dp(10);
        lineParams.gravity = Gravity.CENTER_HORIZONTAL;
        centerContainer.addView(neonLine, lineParams);

        // Subjudul singkat
        TextView splashSubtitle = new TextView(this);
        splashSubtitle.setText("Sistem Ujian Berbasis Komputer");
        splashSubtitle.setTextColor(Color.parseColor("#94A3B8"));
        splashSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        splashSubtitle.setLetterSpacing(0.08f);
        splashSubtitle.setGravity(Gravity.CENTER);
        splashSubtitle.setAlpha(0f);

        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subtitleParams.topMargin = dp(8);
        centerContainer.addView(splashSubtitle, subtitleParams);

        FrameLayout.LayoutParams centerParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
        );
        centerParams.gravity = Gravity.CENTER;
        splashOverlay.addView(centerContainer, centerParams);

        // Info Aplikasi di bagian bawah splash screen
        TextView splashFooter = new TextView(this);
        splashFooter.setText("Aplikasi CBTSELO2 V1.1\nDikembangkan oleh Taufik");
        splashFooter.setTextColor(Color.parseColor("#64748B"));
        splashFooter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        splashFooter.setGravity(Gravity.CENTER);
        splashFooter.setLineSpacing(dp(4), 1.0f);

        FrameLayout.LayoutParams footerParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
        );
        footerParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        footerParams.bottomMargin = dp(36);
        splashOverlay.addView(splashFooter, footerParams);

        rootLayout.addView(splashOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        setContentView(rootLayout);
        hideSystemUI();

        // Jalankan rangkaian animasi splash screen kreatif
        startSplashSequence(splashLogo, splashSubtitle, splashFooter);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setMediaPlaybackRequiresUserGesture(false);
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
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    boolean needsVideo = false;
                    for (String res : request.getResources()) {
                        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res)) {
                            needsVideo = true;
                            break;
                        }
                    }
                    if (!needsVideo) {
                        request.deny();
                        return;
                    }
                    if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.CAMERA)
                            == PackageManager.PERMISSION_GRANTED) {
                        request.grant(request.getResources());
                    } else {
                        pendingPermissionRequest = request;
                        requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA);
                    }
                });
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams fileChooserParams) {
                if (MainActivity.this.filePathCallback != null) {
                    MainActivity.this.filePathCallback.onReceiveValue(null);
                }
                MainActivity.this.filePathCallback = callback;

                if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.CAMERA)
                        != PackageManager.PERMISSION_GRANTED) {
                    requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA);
                }

                isCapturingMedia = true;
                exitKioskMode();

                Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
                    File photoFile = createImageFile();
                    if (photoFile != null) {
                        cameraPhotoUri = FileProvider.getUriForFile(
                                MainActivity.this,
                                getPackageName() + ".fileprovider",
                                photoFile
                        );
                        takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, cameraPhotoUri);
                        takePictureIntent.addFlags(
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION
                        );

                        List<ResolveInfo> resInfoList = getPackageManager()
                                .queryIntentActivities(takePictureIntent, PackageManager.MATCH_DEFAULT_ONLY);
                        for (ResolveInfo resolveInfo : resInfoList) {
                            grantUriPermission(
                                    resolveInfo.activityInfo.packageName,
                                    cameraPhotoUri,
                                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION
                            );
                        }
                    }
                }

                Intent contentIntent = new Intent(Intent.ACTION_GET_CONTENT);
                contentIntent.addCategory(Intent.CATEGORY_OPENABLE);
                contentIntent.setType("image/*");

                Intent chooserIntent = new Intent(Intent.ACTION_CHOOSER);
                chooserIntent.putExtra(Intent.EXTRA_INTENT, contentIntent);
                chooserIntent.putExtra(Intent.EXTRA_TITLE, "Ambil Foto Soal");
                if (cameraPhotoUri != null) {
                    chooserIntent.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{takePictureIntent});
                }

                fileChooserLauncher.launch(chooserIntent);
                return true;
            }
        });

        webView.loadUrl(EXAM_URL);
        enterKioskMode();
    }

    private void startSplashSequence(ImageView splashLogo, TextView splashSubtitle, TextView splashFooter) {
        // Kondisi awal logo: muncul dari belakang (kecil & transparan)
        splashLogo.setAlpha(0f);
        splashLogo.setScaleX(0.05f);
        splashLogo.setScaleY(0.05f);

        // Kondisi awal footer
        splashFooter.setAlpha(0f);
        splashFooter.setTranslationY(dp(18));

        // 1. Logo muncul dari belakang menuju posisi tengah dengan pantulan halus
        splashLogo.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(LOGO_ZOOM_IN_DURATION_MS)
                .setInterpolator(new OvershootInterpolator(1.15f))
                .withEndAction(() -> {
                    // Efek mengambang lembut pada logo
                    floatAnimator = ValueAnimator.ofFloat(0f, -dp(8));
                    floatAnimator.setDuration(1400);
                    floatAnimator.setRepeatCount(ValueAnimator.INFINITE);
                    floatAnimator.setRepeatMode(ValueAnimator.REVERSE);
                    floatAnimator.setInterpolator(new LinearInterpolator());
                    floatAnimator.addUpdateListener(anim ->
                            splashLogo.setTranslationY((float) anim.getAnimatedValue()));
                    floatAnimator.start();

                    // 2. Mulai teks mengetik satu per satu
                    startTypingAnimation(splashSubtitle);
                })
                .start();

        // Footer muncul lembut
        splashFooter.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(350)
                .setDuration(800)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void startTypingAnimation(TextView splashSubtitle) {
        typingIndex = 0;
        Runnable runnable = new Runnable() {
            @Override
            public void run() {
                if (splashDismissed) {
                    return;
                }
                if (typingIndex < TYPING_TEXT.length()) {
                    // Tampilkan teks + kursor "|" saat mengetik
                    typingTextView.setText(TYPING_TEXT.substring(0, typingIndex + 1) + "|");
                    typingIndex++;
                    typingHandler.postDelayed(this, TYPING_CHAR_DELAY_MS);
                } else {
                    // Hapus kursor dan tampilkan teks utuh
                    typingTextView.setText(TYPING_TEXT);

                    // Munculkan garis aksen neon dan subjudul secara halus
                    neonLine.animate()
                            .scaleX(1f)
                            .alpha(1f)
                            .setDuration(500)
                            .setInterpolator(new DecelerateInterpolator())
                            .start();

                    splashSubtitle.animate()
                            .alpha(1f)
                            .setStartDelay(200)
                            .setDuration(600)
                            .start();

                    // 3. Setelah semua teks tampil, aktifkan efek neon berpendar
                    startNeonGlowEffect();
                }
            }
        };
        typingHandler.postDelayed(runnable, 150);
    }

    private void startNeonGlowEffect() {
        if (splashDismissed || typingTextView == null) {
            return;
        }
        typingTextView.setTextColor(Color.parseColor("#E0F2FE"));

        neonAnimator = ValueAnimator.ofFloat(6f, 28f, 12f, 36f, 16f, 30f);
        neonAnimator.setDuration(NEON_HOLD_DURATION_MS);
        neonAnimator.addUpdateListener(animation -> {
            float radius = (float) animation.getAnimatedValue();
            typingTextView.setShadowLayer(radius, 0f, 0f, Color.parseColor("#00E5FF"));
        });
        neonAnimator.start();

        // 4. Setelah efek neon selesai, masuk ke halaman utama dengan lembut
        typingHandler.postDelayed(this::fadeToMainApp, NEON_HOLD_DURATION_MS);
    }

    private void fadeToMainApp() {
        if (splashDismissed || splashOverlay == null) {
            return;
        }
        splashDismissed = true;
        if (neonAnimator != null) {
            neonAnimator.cancel();
        }
        if (floatAnimator != null) {
            floatAnimator.cancel();
        }
        if (particleView != null) {
            particleView.stop();
        }
        typingHandler.removeCallbacksAndMessages(null);

        // Transisi fade-out lembut ke halaman utama
        splashOverlay.animate()
                .alpha(0f)
                .setDuration(FADE_OUT_TO_MAIN_MS)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    if (splashOverlay != null) {
                        splashOverlay.setVisibility(View.GONE);
                    }
                })
                .start();
    }

    // View kustom ringan untuk partikel cahaya lembut di latar belakang splash screen
    private static class ParticleBackgroundView extends View {
        private static final int PARTICLE_COUNT = 26;
        private final float[] x = new float[PARTICLE_COUNT];
        private final float[] y = new float[PARTICLE_COUNT];
        private final float[] r = new float[PARTICLE_COUNT];
        private final float[] speed = new float[PARTICLE_COUNT];
        private final int[] alpha = new int[PARTICLE_COUNT];
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Random random = new Random();
        private boolean initialized = false;
        private boolean running = true;

        ParticleBackgroundView(Context context) {
            super(context);
            paint.setColor(Color.parseColor("#38BDF8"));
        }

        private void init(int w, int h) {
            for (int i = 0; i < PARTICLE_COUNT; i++) {
                x[i] = random.nextFloat() * w;
                y[i] = random.nextFloat() * h;
                r[i] = 2f + random.nextFloat() * 4.5f;
                speed[i] = 0.4f + random.nextFloat() * 1.1f;
                alpha[i] = 30 + random.nextInt(90);
            }
            initialized = true;
        }

        void stop() {
            running = false;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w == 0 || h == 0) {
                return;
            }
            if (!initialized) {
                init(w, h);
            }
            for (int i = 0; i < PARTICLE_COUNT; i++) {
                paint.setAlpha(alpha[i]);
                canvas.drawCircle(x[i], y[i], r[i], paint);
                y[i] -= speed[i];
                if (y[i] < -10f) {
                    y[i] = h + 10f;
                    x[i] = random.nextFloat() * w;
                }
            }
            if (running) {
                postInvalidateOnAnimation();
            }
        }
    }

    private void enterKioskMode() {
        try {
            startLockTask();
        } catch (Exception ignored) {
        }
    }

    private void exitKioskMode() {
        try {
            stopLockTask();
        } catch (Exception ignored) {
        }
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()
        );
    }

    private void showExitPasswordDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("Silahkan masukkan password untuk keluar dari aplikasi");
        input.setPadding(48, 32, 48, 32);

        new AlertDialog.Builder(this)
                .setTitle("Logout / Close App")
                .setMessage("Password 12345678")
                .setView(input)
                .setPositiveButton("Keluar", (dialog, which) -> {
                    String enteredPassword = input.getText().toString();
                    if (EXIT_PASSWORD.equals(enteredPassword)) {
                        exitKioskMode();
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
    protected void onResume() {
        super.onResume();
        hideSystemUI();
        if (!isCapturingMedia) {
            enterKioskMode();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUI();
        } else if (!isCapturingMedia) {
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

    private File createImageFile() {
        try {
            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            return File.createTempFile("CBT_" + timeStamp + "_", ".jpg", storageDir);
        } catch (IOException e) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            Toast.makeText(this,
                    "Gunakan tombol X untuk keluar.",
                    Toast.LENGTH_SHORT).show();
        }
    }
}
