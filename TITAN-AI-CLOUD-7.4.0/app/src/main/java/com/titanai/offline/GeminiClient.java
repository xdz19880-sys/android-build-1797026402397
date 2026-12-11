package com.titanai.offline;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Direct Gemini Developer API client. API keys are sent in the header, never in URLs/logs. */
public final class GeminiClient {
    private GeminiClient() {}
    public static String ask(String apiKey, String model, String prompt, String instructions) {
        HttpURLConnection c = null;
        try {
            String selected = model == null || model.trim().isEmpty() ? "gemini-3.5-flash-lite" : model.trim();
            if (!selected.matches("[A-Za-z0-9._-]{3,100}")) return "API_ERROR:اسم نموذج Gemini غير صالح.";
            JSONObject body = new JSONObject();
            JSONObject system = new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", instructions == null ? "" : instructions)));
            body.put("systemInstruction", system);
            JSONArray parts = new JSONArray().put(new JSONObject().put("text", prompt == null ? "" : prompt));
            JSONArray contents = new JSONArray().put(new JSONObject().put("role", "user").put("parts", parts));
            body.put("contents", contents);
            body.put("generationConfig", new JSONObject().put("temperature", 0.7).put("maxOutputTokens", 1024));
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/" + selected + ":generateContent");
            c = (HttpURLConnection) url.openConnection();
            c.setRequestMethod("POST"); c.setConnectTimeout(15000); c.setReadTimeout(90000); c.setDoOutput(true);
            c.setRequestProperty("x-goog-api-key", apiKey);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Accept", "application/json");
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = c.getOutputStream()) { out.write(bytes); }
            int code = c.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            String raw;
            try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                if (in == null) return "API_ERROR:استجابة فارغة من Gemini.";
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) != -1) { if (out.size() + n > 2 * 1024 * 1024) break; out.write(buf, 0, n); }
                raw = new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
            JSONObject json = new JSONObject(raw);
            if (code < 200 || code >= 300) {
                JSONObject err = json.optJSONObject("error");
                String message = err == null ? "HTTP " + code : err.optString("message", "HTTP " + code);
                return "API_ERROR:" + message + " (HTTP " + code + ")";
            }
            JSONArray candidates = json.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) return "API_ERROR:لم يرجع Gemini أي إجابة. قد يكون الطلب محظوراً بسياسة السلامة.";
            JSONObject content = candidates.optJSONObject(0) == null ? null : candidates.optJSONObject(0).optJSONObject("content");
            JSONArray responseParts = content == null ? null : content.optJSONArray("parts");
            StringBuilder answer = new StringBuilder();
            if (responseParts != null) for (int i = 0; i < responseParts.length(); i++) {
                JSONObject part = responseParts.optJSONObject(i); if (part != null) { String t = part.optString("text", ""); if (!t.isEmpty()) { if (answer.length() > 0) answer.append("\n"); answer.append(t); } }
            }
            if (answer.toString().trim().isEmpty()) return "API_ERROR:وصل رد فارغ من Gemini. تحقق من النموذج أو أعد المحاولة.";
            return answer.toString().trim();
        } catch (java.net.SocketTimeoutException e) { return "API_ERROR:انتهت مهلة الاتصال بـ Gemini. تحقق من الإنترنت."; }
        catch (Exception e) { return "API_ERROR:" + (e.getMessage() == null ? "تعذر الاتصال بـ Gemini." : e.getMessage()); }
        finally { if (c != null) c.disconnect(); }
    }
}
