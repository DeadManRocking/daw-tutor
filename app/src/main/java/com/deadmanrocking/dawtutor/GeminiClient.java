package com.deadmanrocking.dawtutor;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal Gemini REST client. One call carries the learner's voice (WAV) and a screenshot
 * (JPEG); the model hears, sees and answers in a single round trip.
 */
final class GeminiClient {

    static final class Reply {
        String heard = "";
        String say = "";
    }

    static final class ApiException extends IOException {
        final int code;
        ApiException(int code, String msg) { super(msg); this.code = code; }
    }

    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/";
    private static final int MAX_HISTORY = 24;

    private final String apiKey;
    private String model;
    private final List<JSONObject> history = new ArrayList<>();

    GeminiClient(String apiKey, String model) {
        this.apiKey = apiKey;
        this.model = model;
    }

    String model() { return model; }
    void clearHistory() { history.clear(); }
    void model(String m) { model = m; }

    /**
     * @param note  text for this turn (context such as "session start" or a button press)
     * @param wav   learner's voice, or null
     * @param jpeg  screenshot, or null
     */
    Reply ask(String systemPrompt, String note, byte[] wav, byte[] jpeg)
            throws IOException, JSONException {
        JSONArray userParts = new JSONArray();
        userParts.put(new JSONObject().put("text", note));
        if (wav != null) userParts.put(inline("audio/wav", wav));
        if (jpeg != null) userParts.put(inline("image/jpeg", jpeg));

        JSONArray contents = new JSONArray();
        for (JSONObject h : history) contents.put(h);
        contents.put(new JSONObject().put("role", "user").put("parts", userParts));

        JSONObject body = new JSONObject()
                .put("systemInstruction", new JSONObject().put("parts",
                        new JSONArray().put(new JSONObject().put("text", systemPrompt))))
                .put("contents", contents)
                .put("generationConfig", new JSONObject()
                        .put("temperature", 0.4)
                        .put("maxOutputTokens", 4096)
                        .put("responseMimeType", "application/json")
                        .put("responseSchema", schema()));

        String raw = post(BASE + "models/" + model + ":generateContent", body.toString());
        String text = extractText(new JSONObject(raw));
        Reply r = parseReply(text);

        // History keeps text only (no audio/images) so requests stay small and fast.
        String userText = (r.heard == null || r.heard.isEmpty())
                ? note : note + "\nLearner said: \"" + r.heard + "\"";
        history.add(new JSONObject().put("role", "user").put("parts",
                new JSONArray().put(new JSONObject().put("text", userText))));
        history.add(new JSONObject().put("role", "model").put("parts",
                new JSONArray().put(new JSONObject().put("text", text))));
        while (history.size() > MAX_HISTORY) history.remove(0);
        // Gemini expects the conversation to start with a user turn.
        while (!history.isEmpty() && !"user".equals(history.get(0).optString("role"))) {
            history.remove(0);
        }
        return r;
    }

    /** Lists model IDs that support generateContent and look usable for this app. */
    List<String> listModels() throws IOException, JSONException {
        String raw = get(BASE + "models?pageSize=200");
        JSONArray arr = new JSONObject(raw).optJSONArray("models");
        List<String> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject m = arr.getJSONObject(i);
            String name = m.optString("name").replace("models/", "");
            JSONArray methods = m.optJSONArray("supportedGenerationMethods");
            boolean gen = false;
            if (methods != null) {
                for (int j = 0; j < methods.length(); j++) {
                    if ("generateContent".equals(methods.optString(j))) gen = true;
                }
            }
            String n = name.toLowerCase();
            if (!gen || !n.startsWith("gemini")) continue;
            if (n.contains("tts") || n.contains("image") || n.contains("embedding")
                    || n.contains("live") || n.contains("transcribe") || n.contains("robotics")
                    || n.contains("computer-use") || n.contains("translate")) continue;
            out.add(name);
        }
        return out;
    }

    /** Flash-Lite models (far bigger free quota), newest first. */
    static List<String> liteCandidates(List<String> models) {
        List<String> out = new ArrayList<>();
        for (String m : models) {
            String n = m.toLowerCase();
            if (n.contains("flash-lite") && !n.contains("preview") && !n.contains("exp")
                    && !n.contains("latest")) out.add(m);
        }
        java.util.Collections.sort(out, java.util.Collections.reverseOrder());
        return out;
    }

    /** Picks the best default from a model list: newest plain Flash, else first entry. */
    static String pickFlash(List<String> models) {
        String best = null;
        for (String m : models) {
            String n = m.toLowerCase();
            if (n.contains("flash") && !n.contains("lite") && !n.contains("preview")
                    && !n.contains("exp")) {
                if (best == null || m.compareTo(best) > 0) best = m;
            }
        }
        if (best == null) {
            for (String m : models) {
                if (m.toLowerCase().contains("flash")) return m;
            }
        }
        if (best == null && !models.isEmpty()) best = models.get(0);
        return best;
    }

    private static JSONObject schema() throws JSONException {
        JSONObject props = new JSONObject()
                .put("heard", new JSONObject().put("type", "STRING")
                        .put("description", "Verbatim transcript of what the learner said; empty if no clear speech."))
                .put("say", new JSONObject().put("type", "STRING")
                        .put("description", "What the tutor says out loud next. Spoken text only."));
        return new JSONObject().put("type", "OBJECT").put("properties", props)
                .put("required", new JSONArray().put("heard").put("say"));
    }

    private static JSONObject inline(String mime, byte[] data) throws JSONException {
        return new JSONObject().put("inlineData", new JSONObject()
                .put("mimeType", mime)
                .put("data", Base64.encodeToString(data, Base64.NO_WRAP)));
    }

    private static String extractText(JSONObject resp) throws IOException {
        JSONArray cands = resp.optJSONArray("candidates");
        if (cands == null || cands.length() == 0) {
            JSONObject fb = resp.optJSONObject("promptFeedback");
            throw new IOException("No answer from the model"
                    + (fb != null ? " (" + fb.optString("blockReason") + ")" : ""));
        }
        JSONObject content = cands.optJSONObject(0).optJSONObject("content");
        StringBuilder sb = new StringBuilder();
        if (content != null && content.optJSONArray("parts") != null) {
            JSONArray parts = content.optJSONArray("parts");
            for (int i = 0; i < parts.length(); i++) {
                JSONObject p = parts.optJSONObject(i);
                if (p == null || p.optBoolean("thought", false)) continue;
                sb.append(p.optString("text", ""));
            }
        }
        if (sb.length() == 0) throw new IOException("Empty answer from the model");
        return sb.toString();
    }

    static Reply parseReply(String text) {
        Reply r = new Reply();
        String t = text.trim();
        if (t.startsWith("```")) {
            int a = t.indexOf('{');
            int b = t.lastIndexOf('}');
            if (a >= 0 && b > a) t = t.substring(a, b + 1);
        }
        try {
            JSONObject o = new JSONObject(t);
            r.heard = o.optString("heard", "");
            r.say = o.optString("say", "");
        } catch (JSONException e) {
            r.say = t;   // model ignored the schema; speak what it wrote
        }
        return r;
    }

    private String post(String url, String json) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("x-goog-api-key", apiKey);
        try (OutputStream os = c.getOutputStream()) {
            os.write(json.getBytes(StandardCharsets.UTF_8));
        }
        return read(c);
    }

    private String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("x-goog-api-key", apiKey);
        return read(c);
    }

    private static String read(HttpURLConnection c) throws IOException {
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String body = "";
        if (is != null) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = is.read(b)) > 0) bo.write(b, 0, n);
            is.close();
            body = bo.toString("UTF-8");
        }
        c.disconnect();
        if (code >= 400) {
            String msg = body;
            try {
                msg = new JSONObject(body).getJSONObject("error").optString("message", body);
            } catch (JSONException ignored) { }
            throw new ApiException(code, msg);
        }
        return body;
    }
}
