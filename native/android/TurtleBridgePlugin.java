package com.reaper357.turtletube;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.view.WindowManager;
import androidx.activity.result.ActivityResult;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@CapacitorPlugin(name = "TurtleBridge")
public class TurtleBridgePlugin extends Plugin {

    private String pendingShare = null;

    @Override
    public void load() {
        Intent intent = getActivity().getIntent();
        // Ignore a replay of an old share when Android restores the app from recents.
        if (intent != null && (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            capture(intent);
        }
    }

    @Override
    protected void handleOnNewIntent(Intent intent) {
        super.handleOnNewIntent(intent);
        if (capture(intent)) notifyListeners("shared", new JSObject());
    }

    private boolean capture(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return false;
        CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        intent.setAction(Intent.ACTION_MAIN);
        if (text == null) return false;
        pendingShare = text.toString();
        return true;
    }

    @PluginMethod
    public void getShared(PluginCall call) {
        JSObject out = new JSObject();
        out.put("text", pendingShare == null ? "" : pendingShare);
        pendingShare = null;
        call.resolve(out);
    }

    private Intent view(String url) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.addCategory(Intent.CATEGORY_BROWSABLE);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    /** The user's default web browser, so YouTube links don't jump into the YouTube app. */
    private String defaultBrowser() {
        PackageManager pm = getContext().getPackageManager();
        ResolveInfo info = pm.resolveActivity(view("https://example.com"), PackageManager.MATCH_DEFAULT_ONLY);
        if (info != null && info.activityInfo != null && !"android".equals(info.activityInfo.packageName)) {
            return info.activityInfo.packageName;
        }
        List<ResolveInfo> all = pm.queryIntentActivities(view("https://example.com"), PackageManager.MATCH_ALL);
        return all.isEmpty() ? null : all.get(0).activityInfo.packageName;
    }

    @PluginMethod
    public void openUrl(PluginCall call) {
        String url = call.getString("url", "");
        String mode = call.getString("mode", "browser");
        if (url == null || !url.startsWith("https://")) {
            call.reject("Only https links can be opened");
            return;
        }
        try {
            Intent i = view(url);
            if ("chooser".equals(mode)) {
                i = Intent.createChooser(i, "Open with");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            } else {
                String pkg = "browser".equals(mode) ? defaultBrowser() : call.getString("pkg", "");
                if (pkg != null && !pkg.isEmpty()) i.setPackage(pkg);
            }
            getContext().startActivity(i);
            call.resolve();
        } catch (ActivityNotFoundException e) {
            call.reject("That app is not installed or cannot open this link");
        }
    }

    /** Installed apps that can open a YouTube link. */
    @PluginMethod
    public void listApps(PluginCall call) {
        PackageManager pm = getContext().getPackageManager();
        JSArray apps = new JSArray();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo r : pm.queryIntentActivities(view("https://www.youtube.com/watch?v=aaaaaaaaaaa"), PackageManager.MATCH_ALL)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getContext().getPackageName()) || !seen.add(pkg)) continue;
            JSObject app = new JSObject();
            app.put("pkg", pkg);
            app.put("name", String.valueOf(r.loadLabel(pm)));
            apps.put(app);
        }
        JSObject out = new JSObject();
        out.put("apps", apps);
        call.resolve(out);
    }

    @PluginMethod
    public void readClipboard(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            ClipboardManager cm = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = cm == null ? null : cm.getPrimaryClip();
            CharSequence text = clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).coerceToText(getContext()) : "";
            JSObject out = new JSObject();
            out.put("text", text == null ? "" : text.toString());
            call.resolve(out);
        });
    }

    @PluginMethod
    public void saveFile(PluginCall call) {
        String text = call.getString("text", "");
        if (text == null || text.isEmpty()) { call.reject("Nothing to save"); return; }
        // Keep a copy on disk: if Android recreates the app while the file picker is open,
        // the pending call can come back without its data.
        try (FileOutputStream fo = new FileOutputStream(new File(getContext().getCacheDir(), "pending-save.txt"))) {
            fo.write(text.getBytes(StandardCharsets.UTF_8));
            fo.flush();
        } catch (Exception e) { call.reject("Could not prepare the file: " + e.getMessage()); return; }
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(call.getString("mime", "application/json"));
        i.putExtra(Intent.EXTRA_TITLE, call.getString("name", "turtle-tube.json"));
        startActivityForResult(call, i, "saveResult");
    }

    @ActivityCallback
    private void saveResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        Intent data = result.getData();
        if (result.getResultCode() != Activity.RESULT_OK || data == null || data.getData() == null) {
            call.reject("Cancelled");
            return;
        }
        File cached = new File(getContext().getCacheDir(), "pending-save.txt");
        try {
            byte[] bytes;
            String text = call.getString("text", "");
            if (text != null && !text.isEmpty()) {
                bytes = text.getBytes(StandardCharsets.UTF_8);
            } else {
                bytes = new byte[(int) cached.length()];
                try (java.io.FileInputStream fi = new java.io.FileInputStream(cached)) {
                    int off = 0, n;
                    while (off < bytes.length && (n = fi.read(bytes, off, bytes.length - off)) > 0) off += n;
                }
            }
            if (bytes.length == 0) { call.reject("Nothing to save"); return; }
            OutputStream os = getContext().getContentResolver().openOutputStream(data.getData(), "wt");
            if (os == null) { call.reject("Could not open the chosen file."); return; }
            try { os.write(bytes); os.flush(); } finally { os.close(); }
            cached.delete();
            JSObject ret = new JSObject();
            ret.put("bytes", bytes.length);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Could not write the file: " + e.getMessage());
        }
    }

    @PluginMethod
    public void shareText(PluginCall call) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            String name = call.getString("name", "");
            String text = call.getString("text", "");
            if (name == null || name.isEmpty()) {
                send.setType("text/plain");
                send.putExtra(Intent.EXTRA_TEXT, text);
            } else {
                File dir = new File(getContext().getCacheDir(), "share");
                dir.mkdirs();
                File file = new File(dir, new File(name).getName());
                try (FileOutputStream os = new FileOutputStream(file)) {
                    os.write(text.getBytes(StandardCharsets.UTF_8));
                }
                Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", file);
                send.setType("application/json");
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.setClipData(ClipData.newRawUri(name, uri));
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
            Intent chooser = Intent.createChooser(send, "Share");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(chooser);
            call.resolve();
        } catch (Exception e) {
            call.reject("Could not share: " + e.getMessage());
        }
    }

    @PluginMethod
    public void setSecure(PluginCall call) {
        boolean on = Boolean.TRUE.equals(call.getBoolean("on", false));
        getActivity().runOnUiThread(() -> {
            if (on) getActivity().getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            else getActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            call.resolve();
        });
    }
}
