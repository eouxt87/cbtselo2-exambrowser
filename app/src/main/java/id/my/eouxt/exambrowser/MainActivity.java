package id.my.eouxt.exambrowser;

import android.Manifest;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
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
import android.view.animation.AccelerateInterpolator;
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

public class MainActivity extends AppCompatActivity {

    private static final String EXAM_URL = "https://eouxt.my.id/cbtselo2";
    private static final String ALLOWED_HOST = "eouxt.my.id";
    private static final String CUSTOM_USER_AGENT = "ExamBrowserCBTSelo2/1.0";
    private static final String EXIT_PASSWORD = "12345678";

    // Pengaturan animasi teks mengetik & neon
    private static final String TYPING_TEXT = "UPT SD NEGERI SELOGABUS 2";
    private static final long TYPING_START_DELAY_MS = 600;
    private static final long TYPING_CHAR_DELAY_MS = 85;
    private static final long NEON_HOLD_DURATION_MS = 1800;

    private WebView webView;
    private FrameLayout splashOverlay;
    private TextView typingTextView;
    private ValueAnimator neonAnimator;
    private ValueAnimator ringAnimator;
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

        // Splash screen lokal bergaya Lottie (glow ring berdenyut + logo zoom-in + teks mengetik + neon)
        splashOverlay = new FrameLayout(this);
        splashOverlay.setBackgroundColor(Color.parseColor("#0F172A"));

        LinearLayout centerContainer = new LinearLayout(this);
        centerContainer.setOrientation(LinearLayout.VERTICAL);
        centerContainer.setGravity(Gravity.CENTER_HORIZONTAL);
        centerContainer.setPadding(dp(24), dp(24), dp(24), dp(24));

        // Wadah logo dengan lingkaran cahaya bergaya Lottie di belakangnya
        FrameLayout logoWrapper = new FrameLayout(this);
        int ringSize = dp(200);
        LinearLayout.LayoutParams wrapperParams = new LinearLayout.LayoutParams(ringSize, ringSize);
        wrapperParams.gravity = Gravity.CENTER_HORIZONTAL;

        View glowRing = new View(this);
        GradientDrawable ringDrawable = new GradientDrawable();
        ringDrawable.setShape(GradientDrawable.OVAL);
        ringDrawable.setColor(Color.parseColor("#1A00E5FF"));
        ringDrawable.setStroke(dp(3), Color.parseColor("#8038BDF8"));
        glowRing.setBackground(ringDrawable);
        FrameLayout.LayoutParams ringParams = new FrameLayout.LayoutParams(ringSize, ringSize);
        ringParams.gravity = Gravity.CENTER;
        logoWrapper.addView(glowRing, ringParams);

        ImageView splashLogo = new ImageView(this);
        splashLogo.setImageResource(R.drawable.logo);
        splashLogo.setAdjustViewBounds(true);
        splashLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams logoParams = new FrameLayout.LayoutParams(dp(145), dp(145));
        logoParams.gravity = Gravity.CENTER;
        logoWrapper.addView(splashLogo, logoParams);

        centerContainer.addView(logoWrapper, wrapperParams);

        // Teks animasi mengetik di bawah logo
        typingTextView = new TextView(this);
        typingTextView.setText("");
        typingTextView.setTextColor(Color.parseColor("#E2E8F0"));
        typingTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        typingTextView.setTypeface(Typeface.DEFAULT_BOLD);
        typingTextView.setGravity(Gravity.CENTER);
        typingTextView.setLetterSpacing(0.05f);
        typingTextView.setLayerType(View.LAYER_TYPE_SOFTWARE, null);

        LinearLayout.LayoutParams typingParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        typingParams.topMargin = dp(22);
        centerContainer.addView(typingTextView, typingParams);

        FrameLayout.LayoutParams centerParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
        );
        centerParams.gravity = Gravity.CENTER;
        splashOverlay.addView(centerContainer, centerParams);

        // Info Aplikasi di bagian bawah splash screen
        TextView splashFooter = new TextView(this);
        splashFooter.setText("Aplikasi CBTSELO2 V1.1\nDikembangkan oleh Taufik");
        splashFooter.setTextColor(Color.parseColor("#94A3B8"));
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

        // Jalankan animasi logo bergaya Lottie
        startLogoLottieStyleAnimation(splashLogo, glowRing, splashFooter);

        // Jalankan animasi teks mengetik -> Efek Neon -> Zoom-in ke halaman utama
        startTypingAnimation();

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

    private void startLogoLottieStyleAnimation(ImageView splashLogo, View glowRing, TextView splashFooter) {
        // Animasi logo: zoom-in memantul halus
        splashLogo.setAlpha(0f);
        splashLogo.setScaleX(0.3f);
        splashLogo.setScaleY(0.3f);
        splashLogo.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(1000)
                .setInterpolator(new OvershootInterpolator(1.3f))
                .start();

        // Animasi lingkaran cahaya berdenyut lembut (pulse) seperti animasi Lottie
        ringAnimator = ValueAnimator.ofFloat(0.82f, 1.08f);
        ringAnimator.setDuration(1200);
        ringAnimator.setRepeatCount(ValueAnimator.INFINITE);
        ringAnimator.setRepeatMode(ValueAnimator.REVERSE);
        ringAnimator.setInterpolator(new LinearInterpolator());
        ringAnimator.addUpdateListener(anim -> {
            float scale = (float) anim.getAnimatedValue();
            glowRing.setScaleX(scale);
            glowRing.setScaleY(scale);
        });
        ringAnimator.start();

        // Animasi teks footer meluncur naik & fade-in
        splashFooter.setAlpha(0f);
        splashFooter.setTranslationY(dp(18));
        splashFooter.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(300)
                .setDuration(800)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void startTypingAnimation() {
        typingIndex = 0;
        Runnable runnable = new Runnable() {
            @Override
            public void run() {
                if (typingIndex <= TYPING_TEXT.length()) {
                    typingTextView.setText(TYPING_TEXT.substring(0, typingIndex));
                    typingIndex++;
                    typingHandler.postDelayed(this, TYPING_CHAR_DELAY_MS);
                } else {
                    startNeonGlowEffect();
                }
            }
        };
        typingHandler.postDelayed(runnable, TYPING_START_DELAY_MS);
    }

    private void startNeonGlowEffect() {
        if (splashDismissed || typingTextView == null) {
            return;
        }
        typingTextView.setTextColor(Color.parseColor("#E0F2FE"));

        neonAnimator = ValueAnimator.ofFloat(6f, 28f, 12f, 34f, 16f);
        neonAnimator.setDuration(NEON_HOLD_DURATION_MS);
        neonAnimator.addUpdateListener(animation -> {
            float radius = (float) animation.getAnimatedValue();
            typingTextView.setShadowLayer(radius, 0f, 0f, Color.parseColor("#00E5FF"));
        });
        neonAnimator.start();

        typingHandler.postDelayed(this::zoomIntoMainApp, NEON_HOLD_DURATION_MS);
    }

    private void zoomIntoMainApp() {
        if (splashDismissed || splashOverlay == null) {
            return;
        }
        splashDismissed = true;
        if (neonAnimator != null) {
            neonAnimator.cancel();
        }
        if (ringAnimator != null) {
            ringAnimator.cancel();
        }
        typingHandler.removeCallbacksAndMessages(null);

        splashOverlay.animate()
                .scaleX(1.35f)
                .scaleY(1.35f)
                .alpha(0f)
                .setDuration(550)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> {
                    if (splashOverlay != null) {
                        splashOverlay.setVisibility(View.GONE);
                    }
                })
                .start();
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
        input.setHint("Masukkan password 12345678 untuk keluar aplikasi");
        input.setPadding(48, 32, 48, 32);

        new AlertDialog.Builder(this)
                .setTitle("Logout / Close App")
                .setMessage("Masukkan password \"12345678\" untuk keluar aplikasi.")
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
