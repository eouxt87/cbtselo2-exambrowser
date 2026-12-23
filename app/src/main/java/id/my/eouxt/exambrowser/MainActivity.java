package id.my.eouxt.exambrowser;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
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
    private static final long SPLASH_DURATION_MS = 3000;

    private WebView webView;
    private FrameLayout splashOverlay;
    private boolean splashDismissed = false;
    private boolean isCapturingMedia = false;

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

        // Tombol Close App persegi (X) di kanan atas, tepat menutupi tombol logout web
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

        // Splash screen lokal dengan animasi
        splashOverlay = new FrameLayout(this);
        splashOverlay.setBackgroundColor(Color.parseColor("#0F172A"));

        ImageView splashLogo = new ImageView(this);
        splashLogo.setImageResource(R.drawable.splash_logo);
        splashLogo.setAdjustViewBounds(true);
        splashLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);

        FrameLayout.LayoutParams logoParams = new FrameLayout.LayoutParams(dp(160), dp(160));
        logoParams.gravity = Gravity.CENTER;
        splashOverlay.addView(splashLogo, logoParams);

        // Info Aplikasi di bagian bawah splash screen
        TextView splashFooter = new TextView(this);
        splashFooter.setText("Aplikasi CBTSELO2 V1.1\nDikembangkan oleh Taufik");
        splashFooter.setTextColor(Color.parseColor("#CBD5E1"));
        splashFooter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        splashFooter.setGravity(Gravity.CENTER);
        splashFooter.setLineSpacing(dp(4), 1.0f);

        FrameLayout.LayoutParams footerParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
        );
        footerParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        footerParams.bottomMargin = dp(40);
        splashOverlay.addView(splashFooter, footerParams);

        rootLayout.addView(splashOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        setContentView(rootLayout);
        hideSystemUI();

        // Jalankan animasi masuk logo & teks splash
        startSplashAnimations(splashLogo, splashFooter);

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

                // Lepas sementara Lock Task agar kamera sistem bisa terbuka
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

        // Jeda splash screen tepat 3 detik sebelum memudar keluar
        new Handler(Looper.getMainLooper()).postDelayed(this::dismissSplash, SPLASH_DURATION_MS);

        webView.loadUrl(EXAM_URL);
        enterKioskMode();
    }

    private void startSplashAnimations(ImageView splashLogo, TextView splashFooter) {
        // Kondisi awal logo: transparan & diperkecil
        splashLogo.setAlpha(0f);
        splashLogo.setScaleX(0.4f);
        splashLogo.setScaleY(0.4f);

        // Kondisi awal teks: transparan & sedikit turun
        splashFooter.setAlpha(0f);
        splashFooter.setTranslationY(dp(24));

        // Animasi logo zoom-in memantul halus & fade-in
        splashLogo.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(1000)
                .setInterpolator(new OvershootInterpolator(1.2f))
                .withEndAction(() -> {
                    // Efek denyut (pulse) lembut saat jeda 3 detik berlangsung
                    if (!splashDismissed) {
                        splashLogo.animate()
                                .scaleX(1.06f)
                                .scaleY(1.06f)
                                .setDuration(700)
                                .setInterpolator(new DecelerateInterpolator())
                                .withEndAction(() -> {
                                    if (!splashDismissed) {
                                        splashLogo.animate()
                                                .scaleX(1f)
                                                .scaleY(1f)
                                                .setDuration(700)
                                                .setInterpolator(new DecelerateInterpolator())
                                                .start();
                                    }
                                })
                                .start();
                    }
                })
                .start();

        // Animasi teks meluncur naik & fade-in
        splashFooter.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(350)
                .setDuration(800)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void dismissSplash() {
        if (splashDismissed || splashOverlay == null) {
            return;
        }
        splashDismissed = true;
        splashOverlay.animate()
                .alpha(0f)
                .setDuration(500)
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
