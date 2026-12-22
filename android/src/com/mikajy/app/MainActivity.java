package com.mikajy.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Immersive, offline-first WebView shell. The page is loaded from the APK's assets only; every other
 * navigation is refused and the WebView's network loads are blocked. The only network use is the optional update
 * check and update download in {@link UpdateChecker}, run natively and reported to the page through the bridge;
 * {@link SelfInstaller} hands a verified update to Android's installer.
 */
public class MainActivity extends Activity {
  private static final String TAG = "Mikajy";
  private static final String PAGE = "file:///android_asset/index.html";
  private static final String ASSET_PREFIX = "file:///android_asset/";
  private static final int MAX_TEXT_CHARS = 256 * 1024;
  private static final int MAX_BASE64_CHARS = 8 * 1024 * 1024;
  private static final int MAX_PNG_BYTES = 6 * 1024 * 1024;
  private static final byte[] PNG_MAGIC = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};

  private WebView web;
  private ExecutorService io;
  private ExecutorService net;
  private final AtomicBoolean updating = new AtomicBoolean(false);
  /** A verified update waiting for the user to allow "Install unknown apps" (resumed in onResume). */
  private File awaitingPermission;
  /** The verified update being installed, and whether Android's installer screen was already tried for it. */
  private File installing;
  private boolean triedScreen;

  private void immersive() {
    getWindow().getDecorView().setSystemUiVisibility(
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
  }

  static boolean isPng(byte[] data) {
    if (data == null || data.length < PNG_MAGIC.length) return false;
    for (int i = 0; i < PNG_MAGIC.length; i++) if (data[i] != PNG_MAGIC[i]) return false;
    return true;
  }

  /** Methods exposed to the (local, trusted) page. Each one validates its input. */
  public class Bridge {
    @JavascriptInterface public void copy(final String text) {
      if (text == null || text.length() > MAX_TEXT_CHARS) return;
      runOnUiThread(new Runnable() { @Override public void run() {
        ClipboardManager clip = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clip != null) clip.setPrimaryClip(ClipData.newPlainText("Mikajy", text));
      }});
    }

    @JavascriptInterface public void shareText(final String text) {
      if (text == null || text.length() > MAX_TEXT_CHARS) return;
      runOnUiThread(new Runnable() { @Override public void run() {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(send, "Share"));
      }});
    }

    @JavascriptInterface public void shareImage(final String base64) {
      if (base64 == null || base64.length() > MAX_BASE64_CHARS) return;
      io.execute(new Runnable() { @Override public void run() {
        try {
          final byte[] image = Base64.decode(base64, Base64.DEFAULT);
          if (image.length > MAX_PNG_BYTES || !isPng(image)) return;
          File dir = ShareProvider.shareDir(MainActivity.this);
          if (!dir.isDirectory() && !dir.mkdirs()) return;
          try (FileOutputStream out = new FileOutputStream(new File(dir, ShareProvider.FILE_NAME))) {
            out.write(image);
          }
          runOnUiThread(new Runnable() { @Override public void run() {
            Uri uri = Uri.parse("content://" + ShareProvider.AUTHORITY + "/" + ShareProvider.FILE_NAME
                + "?t=" + System.currentTimeMillis());
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("image/png");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "Share image"));
          }});
        } catch (IllegalArgumentException | IOException e) {
          Log.e(TAG, "Image sharing failed", e);
        }
      }});
    }

    /** The installed versionName, e.g. "5.0". */
    @JavascriptInterface public String version() {
      try {
        String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        return name == null ? "" : name;
      } catch (PackageManager.NameNotFoundException e) {
        return "";
      }
    }

    /** Asks GitHub for the newest release; the answer arrives asynchronously in window.onUpdateResult(json). */
    @JavascriptInterface public void checkForUpdates() {
      final ExecutorService worker = net;
      if (worker == null) return;
      worker.execute(new Runnable() { @Override public void run() {
        final String answer = UpdateChecker.check();
        runOnUiThread(new Runnable() { @Override public void run() {
          if (web != null) {
            web.evaluateJavascript("window.onUpdateResult&&window.onUpdateResult(" + JSONObject.quote(answer) + ")", null);
          }
        }});
      }});
    }

    /**
     * Downloads the release APK, verifies it against the release's SHA256SUMS.txt and that it is a newer build of this
     * app, then installs it with Android's installer. Progress arrives in window.onUpdateProgress(json):
     * {"state":"downloading","p":0..1} | {"state":"verifying"} | {"state":"permission"} | {"state":"installing"} |
     * {"state":"confirm"} | {"state":"failed","reason":"offline"|"checksum"|"package"|"permission"|"aborted"|"install"|"error"}.
     */
    @JavascriptInterface public void installUpdate(final String apkUrl, final String sumsUrl) {
      if (!UpdateChecker.isReleaseUrl(apkUrl) || !UpdateChecker.isReleaseUrl(sumsUrl)) return;
      if (confirming) { confirming = false; updating.set(false); }   // Android's confirmation was dismissed without an answer
      final ExecutorService worker = net;
      if (worker == null || !updating.compareAndSet(false, true)) return;
      worker.execute(new Runnable() { @Override public void run() {
        File dir = SelfInstaller.dir(MainActivity.this);
        if (!dir.isDirectory() && !dir.mkdirs()) { failed("error"); return; }
        final File apk = new File(dir, ShareProvider.APK_NAME);
        UpdateChecker.Progress shown = new UpdateChecker.Progress() {
          private long last = -1;   // last reported percent, or byte count when the size is unknown
          @Override public void update(long done, long total) {
            long now = total > 0 ? 100 * done / total : done / (256 * 1024);   // one report per percent / per 256 KB
            if (now == last) return;
            last = now;
            progress("downloading", total > 0 ? now / 100.0 : -1);
          }
        };
        String result = UpdateChecker.download(apkUrl, sumsUrl, apk, shown);
        if ("offline".equals(result)) result = UpdateChecker.download(apkUrl, sumsUrl, apk, shown);   // a dropped connection: once more
        if (!"ok".equals(result)) { failed(result, UpdateChecker.lastDetail); return; }
        report("{\"state\":\"verifying\"}");
        String bad = SelfInstaller.checkArchive(MainActivity.this, apk);
        if (bad != null) { apk.delete(); failed(bad, "not a newer com.mikajy.app"); return; }
        runOnUiThread(new Runnable() { @Override public void run() { installNow(apk); }});
      }});
    }

    /** Opens a release page or APK link in the system browser. Refuses anything outside this project's releases. */
    @JavascriptInterface public void openUpdate(final String url) {
      if (!UpdateChecker.isReleaseUrl(url)) return;
      runOnUiThread(new Runnable() { @Override public void run() {
        try {
          startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
          Log.e(TAG, "No browser for the update link", e);
        }
      }});
    }
  }

  private void report(final String json) {
    runOnUiThread(new Runnable() { @Override public void run() {
      if (web != null) web.evaluateJavascript("window.onUpdateProgress&&window.onUpdateProgress(" + JSONObject.quote(json) + ")", null);
    }});
  }

  private void progress(String state, double p) {
    report("{\"state\":\"" + state + "\",\"p\":" + (p < 0 ? "-1" : String.valueOf(Math.max(0, Math.min(1, p)))) + "}");
  }

  /** Android's confirmation (or installer screen) is showing: a new tap on the page may start over. */
  private volatile boolean confirming;

  private void failed(String reason) { failed(reason, lastDetail); }

  /** Reports a failure with a short detail (Android's own message, an exception) that the page shows under the buttons. */
  private void failed(String reason, String detail) {
    updating.set(false);
    confirming = false;
    lastDetail = "";
    try {
      report(new JSONObject().put("state", "failed").put("reason", reason).put("detail", UpdateChecker.clean(detail)).toString());
    } catch (org.json.JSONException e) {
      report("{\"state\":\"failed\",\"reason\":\"" + reason + "\"}");
    }
  }
  /** Android's message about the last install failure, kept for the report. */
  private String lastDetail = "";

  /** UI thread. Asks once for "Install unknown apps" if Android needs it, then writes the install session off the UI thread. */
  private void installNow(final File apk) {
    if (!SelfInstaller.mayInstall(this)) {
      awaitingPermission = apk;
      report("{\"state\":\"permission\"}");
      try {
        SelfInstaller.askPermission(this);
      } catch (ActivityNotFoundException e) {
        awaitingPermission = null;
        failed("permission");
      }
      return;
    }
    installing = apk;
    triedScreen = false;
    report("{\"state\":\"installing\"}");
    io.execute(new Runnable() { @Override public void run() {
      try {
        SelfInstaller.install(MainActivity.this, apk);
      } catch (IOException | RuntimeException e) {
        Log.e(TAG, "Update install failed", e);
        final String why = UpdateChecker.detail(e);
        runOnUiThread(new Runnable() { @Override public void run() { lastDetail = why; sessionFailed("install"); }});
      }
    }});
  }

  /** UI thread. The install session failed: try Android's own installer screen once, unless the package itself was refused. */
  private void sessionFailed(String why) {
    File apk = installing;
    if (("install".equals(why) || "blocked".equals(why)) && !triedScreen && apk != null && apk.isFile()) {
      triedScreen = true;
      if (SelfInstaller.openSystemInstaller(this)) { confirming = true; report("{\"state\":\"confirm\"}"); return; }
      lastDetail = (lastDetail.isEmpty() ? "" : lastDetail + "; ") + "no installer screen";
    }
    failed(why);
  }

  @Override protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    if (intent == null || !SelfInstaller.ACTION_STATUS.equals(intent.getAction())) return;
    String state = SelfInstaller.onStatus(this, intent);
    String message = intent.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE);
    if (message != null) lastDetail = message;
    if ("confirm".equals(state)) { confirming = true; report("{\"state\":\"confirm\"}"); }
    else if ("installed".equals(state)) { updating.set(false); confirming = false; report("{\"state\":\"installed\"}"); }
    else if ("aborted".equals(state) || "conflict".equals(state)) failed(state);
    else sessionFailed(state);
  }

  /** The answer of Android's installer screen (fallback path). Success replaces the app, so only failures arrive here. */
  @Override protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request != SelfInstaller.REQUEST_SYSTEM_INSTALL) return;
    if (result == RESULT_OK) { updating.set(false); confirming = false; report("{\"state\":\"installed\"}"); }
    else failed(result == RESULT_CANCELED ? "aborted" : "install", "installer screen result " + result);
  }

  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    io = Executors.newSingleThreadExecutor();
    net = Executors.newSingleThreadExecutor();
    // The shared PNG is only needed for the lifetime of one share action; drop leftovers.
    io.execute(new Runnable() { @Override public void run() {
      ShareProvider.clear(MainActivity.this);
      SelfInstaller.clear(MainActivity.this);   // a finished (or abandoned) update download
    }});

    web = new WebView(this);
    web.setBackgroundColor(Color.BLACK);
    // Fast ink: deliver the pen's movements as they happen, not once per screen refresh.
    web.setOnTouchListener(new View.OnTouchListener() {
      @Override public boolean onTouch(View view, MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) view.requestUnbufferedDispatch(event);
        return false;   // the page still receives the touch
      }
    });
    getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
    setContentView(web);

    WebView.setWebContentsDebuggingEnabled(false);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);          // the app is JavaScript
    s.setDomStorageEnabled(true);          // settings, history, personalisation
    s.setAllowFileAccess(false);           // file:///android_asset stays reachable regardless
    s.setAllowFileAccessFromFileURLs(false);
    s.setAllowUniversalAccessFromFileURLs(false);
    s.setAllowContentAccess(false);
    s.setGeolocationEnabled(false);
    s.setSaveFormData(false);
    s.setJavaScriptCanOpenWindowsAutomatically(false);
    s.setSupportMultipleWindows(false);
    s.setBlockNetworkLoads(true);
    s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
        return url == null || !url.startsWith(ASSET_PREFIX);
      }
    });
    web.setOverScrollMode(View.OVER_SCROLL_NEVER);
    web.addJavascriptInterface(new Bridge(), "Android");
    web.loadUrl(PAGE);
    immersive();
  }

  @Override protected void onResume() {
    super.onResume();
    if (web != null) web.onResume();
    File apk = awaitingPermission;
    if (apk != null) {   // back from "Install unknown apps"
      awaitingPermission = null;
      if (SelfInstaller.mayInstall(this)) installNow(apk); else { apk.delete(); failed("permission"); }
    }
  }

  @Override protected void onPause() { if (web != null) web.onPause(); super.onPause(); }

  @Override protected void onDestroy() {
    if (io != null) { io.shutdown(); io = null; }
    if (net != null) { net.shutdown(); net = null; }
    if (web != null) {
      web.removeJavascriptInterface("Android");
      web.destroy();
      web = null;
    }
    super.onDestroy();
  }

  @Override public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    if (focus) immersive();
  }

  @Override public void onBackPressed() {
    if (web == null) { super.onBackPressed(); return; }
    web.evaluateJavascript("(window.onBack&&window.onBack())?'1':'0'", new ValueCallback<String>() {
      @Override public void onReceiveValue(String result) {
        if (!"\"1\"".equals(result)) MainActivity.super.onBackPressed();
      }
    });
  }
}
