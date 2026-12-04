package com.deadmanrocking.dawtutor;

import android.content.Context;
import android.content.SharedPreferences;

/** Small wrapper around SharedPreferences. */
final class Prefs {
    static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";

    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getSharedPreferences("dawtutor", Context.MODE_PRIVATE);
        // One-time move off the plain Flash model, whose free tier is only ~20 requests/day.
        if (!sp.getBoolean("liteMigrated", false)) {
            if ("gemini-3.5-flash".equals(sp.getString("model", ""))) {
                sp.edit().putString("model", DEFAULT_MODEL).apply();
            }
            sp.edit().putBoolean("liteMigrated", true).apply();
        }
    }

    String apiKey() { return sp.getString("apiKey", ""); }
    void apiKey(String v) { sp.edit().putString("apiKey", v.trim()).apply(); }

    String groqKey() { return sp.getString("groqKey", ""); }
    void groqKey(String v) { sp.edit().putString("groqKey", v.trim()).apply(); }

    String model() { return sp.getString("model", DEFAULT_MODEL); }
    void model(String v) { sp.edit().putString("model", v.trim()).apply(); }

    String dawId() { return sp.getString("daw", Daws.ALL[0].id); }
    void dawId(String v) { sp.edit().putString("daw", v).apply(); }

    boolean handsFree() { return sp.getBoolean("handsFree", true); }
    void handsFree(boolean v) { sp.edit().putBoolean("handsFree", v).apply(); }

    float speechRate() { return sp.getFloat("rate", 1.0f); }
    void speechRate(float v) { sp.edit().putFloat("rate", v).apply(); }
}
