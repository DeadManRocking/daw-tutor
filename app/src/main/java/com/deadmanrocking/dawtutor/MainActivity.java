package com.deadmanrocking.dawtutor;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Setup screen: permissions, Gemini key, music app, and the Start button. */
public class MainActivity extends Activity {

    private static final int REQ_MIC = 1;
    private static final int REQ_NOTIF = 2;
    private static final int REQ_CAPTURE = 3;

    private static final String[] SPEED_LABELS = {"Slow", "Normal", "Brisk", "Fast"};
    private static final float[] SPEED_VALUES = {0.85f, 1.0f, 1.15f, 1.3f};

    private Prefs prefs;
    private TextView micStatus, overlayStatus, notifStatus, runStatus;
    private EditText keyField, modelField, groqField;
    private Spinner dawSpinner, speedSpinner;
    private Button startButton;
    private CheckBox handsFreeBox;
    private Button endButton;
    private final Handler main = new Handler(Looper.getMainLooper());

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(24), dp(20), dp(40));

        TextView title = text("DAW Tutor", 26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);
        col.addView(text("Talk to an AI tutor while you work in your music app. It sees your "
                + "screen and answers out loud.", 15));

        col.addView(header("Music app"));
        dawSpinner = new Spinner(this);
        String[] dawNames = new String[Daws.ALL.length];
        int dsel = 0;
        for (int i = 0; i < dawNames.length; i++) {
            dawNames[i] = Daws.ALL[i].name;
            if (Daws.ALL[i].id.equals(prefs.dawId())) dsel = i;
        }
        dawSpinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, dawNames));
        dawSpinner.setSelection(dsel);
        col.addView(dawSpinner);

        col.addView(header("1. Permissions"));
        micStatus = text("", 15);
        col.addView(row(micStatus, button("Allow mic", v -> requestPermissions(
                new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC))));
        overlayStatus = text("", 15);
        col.addView(row(overlayStatus, button("Allow", v -> openOverlaySettings())));
        notifStatus = text("", 15);
        if (Build.VERSION.SDK_INT >= 33) {
            col.addView(row(notifStatus, button("Allow", v -> requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF))));
        }

        col.addView(header("2. Gemini API key"));
        col.addView(text("Free key: open the link, sign in with Google, tap Create API key, "
                + "copy it and paste it here. The free tier costs $0. For the paid tier, turn "
                + "on billing for the same key; nothing else changes.", 13));
        keyField = new EditText(this);
        keyField.setHint("Paste key (starts with AIza...)");
        keyField.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        keyField.setSingleLine(true);
        keyField.setText(prefs.apiKey());
        col.addView(keyField);
        col.addView(button("Get a free key", v -> openUrl("https://aistudio.google.com/apikey")));

        col.addView(text("Optional backup: free Groq key. When Gemini says it hit its limit, "
                + "the tutor switches to Groq by itself. Leave empty to skip.", 13));
        groqField = new EditText(this);
        groqField.setHint("Paste Groq key (starts with gsk_...)");
        groqField.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        groqField.setSingleLine(true);
        groqField.setText(prefs.groqKey());
        col.addView(groqField);
        col.addView(button("Get a free Groq key", v -> openUrl("https://console.groq.com/keys")));

        col.addView(text("Model", 13));
        modelField = new EditText(this);
        modelField.setSingleLine(true);
        modelField.setText(prefs.model());
        col.addView(row(modelField, button("Pick", v -> pickModel())));

        col.addView(header("3. Options"));

        handsFreeBox = new CheckBox(this);
        handsFreeBox.setText("Hands-free: listen automatically after the tutor speaks");
        handsFreeBox.setChecked(prefs.handsFree());
        col.addView(handsFreeBox);

        col.addView(text("Tutor voice speed", 13));
        speedSpinner = new Spinner(this);
        speedSpinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, SPEED_LABELS));
        int sp = 1;
        for (int i = 0; i < SPEED_VALUES.length; i++) {
            if (Math.abs(SPEED_VALUES[i] - prefs.speechRate()) < 0.01f) sp = i;
        }
        speedSpinner.setSelection(sp);
        col.addView(speedSpinner);

        Button start = button("START TUTOR", v -> startTutor());
        startButton = start;
        start.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(0xFF5E35B1);
        sbg.setCornerRadius(dp(12));
        start.setBackground(sbg);
        start.setTextColor(Color.WHITE);
        start.setPadding(dp(12), dp(16), dp(12), dp(16));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(20);
        col.addView(start, slp);

        runStatus = text("", 14);
        col.addView(runStatus);
        endButton = button("End tutor", v -> {
            startService(new Intent(this, TutorService.class).setAction(TutorService.ACTION_STOP));
            main.postDelayed(this::refresh, 600);
        });
        col.addView(endButton);

        col.addView(header("How it works"));
        col.addView(text(
                "• When asked, allow screen sharing (choose your music app or the entire "
              + "screen) so the tutor can see what you see.\n"
              + "• A purple mic bubble floats over the app. Tap it and talk; tap again or "
              + "just stop talking to send. Tap while it speaks to interrupt.\n"
              + "• Ask anything: \"how do I record a vocal?\", \"what does this button do?\", "
              + "\"why is my track quiet?\". When it walks you through something, say \"done\" "
              + "and it checks your screen before the next step.\n"
              + "• Long-press the bubble for Check my screen, What's this?, Repeat, "
              + "Hands-free on/off and End. Use Check my screen when the mic is busy. Drag the bubble "
              + "anywhere.\n"
              + "• Wear headphones. While the music app is recording it owns the mic, so the "
              + "tutor can't hear you. Without headphones it also stays silent (captions only) "
              + "so its voice doesn't end up in your take.\n"
              + "• The music app works offline; the tutor itself needs internet (each turn "
              + "goes to Google Gemini).",
                14));

        dawSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                startButton.setText("START TUTOR + OPEN " + Daws.ALL[pos].name.toUpperCase());
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        startButton.setText("START TUTOR + OPEN " + Daws.ALL[dsel].name.toUpperCase());

        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private Daws.Profile selectedDaw() {
        return Daws.ALL[dawSpinner.getSelectedItemPosition()];
    }

    private void refresh() {
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        micStatus.setText((mic ? "✅ " : "❌ ") + "Microphone");
        boolean ov = Settings.canDrawOverlays(this);
        overlayStatus.setText((ov ? "✅ " : "❌ ") + "Display over other apps");
        if (Build.VERSION.SDK_INT >= 33) {
            boolean n = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
            notifStatus.setText((n ? "✅ " : "❌ ") + "Notifications (session controls)");
        }
        boolean on = TutorService.running;
        runStatus.setText(on ? "Tutor is running. Pressing Start again switches to the "
                + "selected music app." : "");
        endButton.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private void save() {
        prefs.apiKey(keyField.getText().toString());
        prefs.groqKey(groqField.getText().toString());
        String m = modelField.getText().toString().trim();
        prefs.model(m.isEmpty() ? Prefs.DEFAULT_MODEL : m);
        Daws.Profile d = selectedDaw();
        prefs.dawId(d.id);
        prefs.handsFree(handsFreeBox.isChecked());
        prefs.speechRate(SPEED_VALUES[speedSpinner.getSelectedItemPosition()]);
    }

    private void startTutor() {
        save();
        if (prefs.apiKey().isEmpty() && prefs.groqKey().isEmpty()) {
            toast("Paste your Gemini or Groq API key first.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            toast("Turn on \"Display over other apps\" for DAW Tutor, then come back.");
            openOverlaySettings();
            return;
        }
        if (TutorService.running) {
            startService(new Intent(this, TutorService.class)
                    .setAction(TutorService.ACTION_SWITCH)
                    .putExtra(TutorService.EXTRA_DAW, prefs.dawId()));
            openDaw();
            return;
        }
        MediaProjectionManager mpm =
                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != REQ_CAPTURE) return;
        Intent svc = new Intent(this, TutorService.class)
                .setAction(TutorService.ACTION_START)
                .putExtra(TutorService.EXTRA_DAW, prefs.dawId());
        if (result == RESULT_OK && data != null) {
            svc.putExtra(TutorService.EXTRA_RESULT_CODE, result);
            svc.putExtra(TutorService.EXTRA_RESULT_DATA, data);
        } else {
            toast("Screen sharing skipped: the tutor will hear you but can't see your screen.");
        }
        startForegroundService(svc);
        main.postDelayed(this::openDaw, 400);
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        refresh();
    }

    private void openDaw() {
        Daws.Profile d = Daws.byId(prefs.dawId());
        Intent i = getPackageManager().getLaunchIntentForPackage(d.pkg);
        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } else {
            toast(d.name + " isn't installed. Opening the Play Store.");
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("market://details?id=" + d.pkg)));
            } catch (ActivityNotFoundException e) {
                openUrl("https://play.google.com/store/apps/details?id=" + d.pkg);
            }
        }
    }

    private void openOverlaySettings() {
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    private void pickModel() {
        save();
        if (prefs.apiKey().isEmpty()) {
            toast("Paste your Gemini API key first.");
            return;
        }
        toast("Loading models…");
        new Thread(() -> {
            try {
                List<String> models = new GeminiClient(prefs.apiKey(), prefs.model()).listModels();
                main.post(() -> {
                    if (models.isEmpty()) { toast("No usable models found for this key."); return; }
                    String[] arr = models.toArray(new String[0]);
                    new AlertDialog.Builder(this)
                            .setTitle("Pick a model (Flash = fast, free tier; Pro = smarter, paid)")
                            .setItems(arr, (d, which) -> {
                                modelField.setText(arr[which]);
                                prefs.model(arr[which]);
                            })
                            .show();
                });
            } catch (Exception e) {
                main.post(() -> toast("Couldn't load models: " + e.getMessage()));
            }
        }).start();
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast("No browser found.");
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private TextView header(String s) {
        TextView t = text(s, 18);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(18), 0, dp(4));
        return t;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout row(View left, View right) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(left, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(right);
        return r;
    }
}
