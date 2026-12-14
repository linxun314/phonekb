package com.phonekb;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.text.InputFilter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Feedback is user-reviewed. The only app-initiated request is a read of public releases. */
final class Community {
    private static final String REPO = "linxun314/phonekb";
    private static final String WEB = "https://github.com/" + REPO;
    private final Activity owner;
    private final SharedPreferences prefs;
    private final String version;
    private boolean busy;

    Community(Activity owner, SharedPreferences prefs) {
        this.owner = owner;
        this.prefs = prefs;
        try {
            version = owner.getPackageManager().getPackageInfo(owner.getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private void open(String url) {
        try {
            owner.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException e) {
            message("没有可打开 GitHub 的浏览器");
        }
    }

    private void message(String text) {
        Toast.makeText(owner, text, Toast.LENGTH_SHORT).show();
    }

    void feedback(String mode, boolean pc) {
        LinearLayout box = new LinearLayout(owner);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dpi(owner, 20);
        box.setPadding(pad, 0, pad, 0);
        EditText content = new EditText(owner);
        content.setHint("请描述复现步骤、实际结果和期望效果");
        content.setMinLines(3);
        content.setMaxLines(7);
        content.setFilters(new InputFilter[] { new InputFilter.LengthFilter(600) });
        box.addView(content);
        CheckBox info = new CheckBox(owner);
        info.setText("附上机型和 Android 版本");
        box.addView(info);
        AlertDialog dialog = new AlertDialog.Builder(owner).setTitle("问题反馈 · " + mode)
                .setMessage("GitHub 问题公开可见，请勿填写隐私信息。")
                .setView(box).setPositiveButton("预览", null)
                .setNeutralButton("查看已有问题", (d,i) -> open(WEB + "/issues"))
                .setNegativeButton("取消", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = content.getText().toString().trim();
            if (text.isEmpty()) { content.setError("请先描述问题或建议"); return; }
            String body = "PhoneKB " + version + " · " + mode + (pc ? " · 电脑" : " · 平板")
                    + (info.isChecked() ? "\n" + Build.MODEL + " · Android " + Build.VERSION.RELEASE : "")
                    + "\n\n" + text;
            new AlertDialog.Builder(owner).setTitle("预览 · 到 GitHub 后确认提交")
                    .setMessage(body).setNegativeButton("返回修改", null)
                    .setPositiveButton("前往 GitHub", (d,i) -> open(Uri.parse(WEB + "/issues/new")
                            .buildUpon().appendQueryParameter("title", "[" + mode + "] ")
                            .appendQueryParameter("body", body).build().toString())).show();
        });
    }

    void settings() {
        boolean[] checked = {prefs.getBoolean("check_updates", false), prefs.getBoolean("beta", false)};
        new AlertDialog.Builder(owner).setTitle("PhoneKB " + version)
                .setMultiChoiceItems(new String[]{"启动时检查更新（每天最多一次）", "接收 Beta 测试版"},
                        checked, (d,i,value) -> prefs.edit().putBoolean(i == 0 ? "check_updates" : "beta", value).apply())
                .setPositiveButton("检查更新", (d,i) -> check(true))
                .setNeutralButton("发布记录", (d,i) -> open(WEB + "/releases"))
                .setNegativeButton("完成", null).show();
    }

    void checkIfDue() {
        if (prefs.getBoolean("check_updates", false) &&
                System.currentTimeMillis() - prefs.getLong("last_check",0) >= 86400000L) check(false);
    }

    private void check(boolean manual) {
        if (busy) { if (manual) message("正在检查更新"); return; }
        busy = true;
        boolean beta = prefs.getBoolean("beta", false);
        if (manual) message("正在检查 GitHub 更新…");
        else prefs.edit().putLong("last_check",System.currentTimeMillis()).apply();
        new Thread(() -> {
            try {
                JSONObject best = latest(beta);
                owner.runOnUiThread(() -> finish(manual, beta, best, false));
            } catch (Exception e) {
                owner.runOnUiThread(() -> finish(manual, beta, null, true));
            }
        }, "PhoneKB-updates").start();
    }

    private JSONObject latest(boolean beta) throws Exception {
        String api = "https://api.github.com/repos/" + REPO + "/releases";
        HttpURLConnection conn = (HttpURLConnection) new URL(api + (beta ? "?per_page=30" : "/latest")).openConnection();
        conn.setConnectTimeout(7000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("User-Agent","PhoneKB");
        try (BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder body = new StringBuilder();
            char[] buffer = new char[4096];
            for (int count; (count = in.read(buffer)) >= 0;) {
                if (body.length() + count > 2000000) throw new java.io.IOException();
                body.append(buffer, 0, count);
            }
            JSONArray items = beta ? new JSONArray(body.toString()) : new JSONArray().put(new JSONObject(body.toString()));
            ReleaseVersion best = ReleaseVersion.parse(version);
            if (best == null) throw new java.io.IOException();
            JSONObject selected = null;
            for (int i=0; i<items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                ReleaseVersion candidate = ReleaseVersion.parse(item.optString("tag_name"));
                if (candidate == null || !candidate.eligible(beta, item.optBoolean("prerelease"), item.optBoolean("draft"))) continue;
                if (candidate.compareTo(best) > 0) { best = candidate; selected = item; }
            }
            return selected;
        } finally {
            conn.disconnect();
        }
    }

    private void finish(boolean manual, boolean beta, JSONObject best, boolean failed) {
        busy = false;
        if (owner.isDestroyed() || owner.isFinishing() || beta != prefs.getBoolean("beta",false)) return;
        if (!manual && (!prefs.getBoolean("check_updates", false) || !owner.hasWindowFocus())) return;
        if (failed || best == null) {
            if (manual) message(failed ? "检查失败，请稍后重试或查看发布记录" : "未发现更高版本");
            return;
        }
        String tag = best.optString("tag_name");
        if (!manual && tag.equals(prefs.getString("skip_tag",""))) return;
        String notes = best.optString("body","");
        new AlertDialog.Builder(owner).setTitle("发现新版本 " + tag)
                .setMessage(notes.length() > 900 ? notes.substring(0,900) + "…" : notes)
                .setPositiveButton("查看并下载", (d,i) -> open(WEB + "/releases/tag/" + tag))
                .setNeutralButton("跳过此版", (d,i) -> prefs.edit().putString("skip_tag",tag).apply())
                .setNegativeButton("稍后",null).show();
    }
}
