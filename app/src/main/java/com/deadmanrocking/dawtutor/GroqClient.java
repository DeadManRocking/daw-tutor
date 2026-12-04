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
 * Groq backup client. Groq has no single "voice + screenshot" call, so one turn is two calls:
 * Whisper turns the learner's voice into text, then a vision chat model reads the screenshot
 * and answers. Used when Gemini is rate limited (or when only a Groq key is set).
 */
final class GroqClient {

    private static final String BASE = "https://api.groq.com/openai/v1/";
    private static final String STT_MODEL = "whisper-large-v3-turbo";
    /** Vision-capable chat models, tried in order. */
    private static final String[] MODELS = {
            "qwen/qwen3.8-27b",
            "meta-llama/llama-4-scout-17b-16e-instruct",
    };
    private static final int MAX_HISTORY = 16;

    private final String apiKey;
    private final List<JSONObject> history = new ArrayList<>();

    GroqClient(String apiKey) {
        this.apiKey = apiKey;
    }

    void clearHistory() { history.clear(); }

    GeminiClient.Reply ask(String systemPrompt, String note, byte[] wav, byte[] jpeg)
            throws IOException, JSONException {
        String heard = "";
        if (wav != null) {
            heard = transcribe(wav).trim();
            if (heard.length() < 2) heard = "";
        }

        String userText = note;
        if (wav != null) {
            userText += heard.isEmpty()
                    ? "\nThe voice recording had no clear speech."
                    : "\nLearner said: \"" + heard + "\"";
        }
        String sys = systemPrompt
                + "\n\nIMPORTANT OUTPUT FORMAT FOR THIS TURN: ignore any instruction above about"
                + " JSON or a heard field. The learner's words are already transcribed in the"
                + " note. Reply with ONLY the plain spoken words to say, nothing else.";

        JSONArray userParts = new JSONArray();
        userParts.put(new JSONObject().put("type", "text").put("text", userText));
        if (jpeg != null) {
            userParts.put(new JSONObject().put("type", "image_url").put("image_url",
                    new JSONObject().put("url", "data:image/jpeg;base64,"
                            + Base64.encodeToString(jpeg, Base64.NO_WRAP))));
        }

        JSONArray messages = new JSONArray();
        messages.put(new JSONObject().put("role", "system").put("content", sys));
        for (JSONObject h : history) messages.put(h);
        messages.put(new JSONObject().put("role", "user").put("content", userParts));

        GeminiClient.ApiException last = null;
        String said = null;
        for (String model : MODELS) {
            JSONObject body = new JSONObject()
                    .put("model", model)
                    .put("messages", messages)
                    .put("temperature", 0.4)
                    .put("max_completion_tokens", 1024);
            try {
                String raw = postJson(BASE + "chat/completions", body.toString());
                said = clean(new JSONObject(raw).getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message").optString("content", ""));
                break;
            } catch (GeminiClient.ApiException e) {
                last = e;
                // Model busy, retired or not allowed for this key: try the next one.
                if (e.code != 429 && e.code != 404 && e.code != 400 && e.code != 403) throw e;
            }
        }
        if (said == null) throw last != null ? last : new IOException("Groq gave no answer");

        history.add(new JSONObject().put("role", "user").put("content", userText));
        history.add(new JSONObject().put("role", "assistant").put("content", said));
        while (history.size() > MAX_HISTORY) history.remove(0);

        GeminiClient.Reply r = new GeminiClient.Reply();
        r.heard = heard;
        r.say = said;
        return r;
    }

    /** Strips reasoning tags and a JSON wrapper if the model added one. */
    private static String clean(String s) {
        String t = s == null ? "" : s.replaceAll("(?s)<think>.*?</think>", "").trim();
        if (t.startsWith("{")) {
            try {
                String say = new JSONObject(t).optString("say", "");
                if (!say.isEmpty()) t = say;
            } catch (JSONException ignored) { }
        }
        return t.trim();
    }

    private String transcribe(byte[] wav) throws IOException, JSONException {
        String boundary = "----dawtutor" + System.nanoTime();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        field(bo, boundary, "model", STT_MODEL);
        field(bo, boundary, "response_format", "json");
        bo.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"voice.wav\"\r\n"
                + "Content-Type: audio/wav\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        bo.write(wav);
        bo.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpURLConnection c = (HttpURLConnection) new URL(BASE + "audio/transcriptions")
                .openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setDoOutput(true);
        c.setRequestProperty("Authorization", "Bearer " + apiKey);
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        try (OutputStream os = c.getOutputStream()) {
            os.write(bo.toByteArray());
        }
        return new JSONObject(read(c)).optString("text", "");
    }

    private static void field(ByteArrayOutputStream bo, String boundary, String name, String value)
            throws IOException {
        bo.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private String postJson(String url, String json) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("Authorization", "Bearer " + apiKey);
        try (OutputStream os = c.getOutputStream()) {
            os.write(json.getBytes(StandardCharsets.UTF_8));
        }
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
            throw new GeminiClient.ApiException(code, msg);
        }
        return body;
    }
}
