package com.titanai.offline;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Groq Cloud chat-completions client. Credentials are never logged. */
public final class GroqClient {
    private static final String ENDPOINT = "https://api.groq.com/openai/v1/chat/completions";
    private GroqClient() {}

    public static String ask(String apiKey, String model, String prompt, String instructions) {
        HttpURLConnection c = null;
        try {
            JSONObject body = new JSONObject();
            body.put("model", model == null || model.trim().isEmpty() ? "openai/gpt-oss-20b" : model.trim());
            JSONArray messages = new JSONArray();
            messages.put(new JSONObject().put("role", "system").put("content", instructions == null ? "" : instructions));
            messages.put(new JSONObject().put("role", "user").put("content", prompt == null ? "" : prompt));
            body.put("messages", messages);
            body.put("max_completion_tokens", 1024);
            body.put("stream", false);

            c = (HttpURLConnection) new URL(ENDPOINT).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(15000);
            c.setReadTimeout(90000);
            c.setDoOutput(true);
            c.setRequestProperty("Authorization", "Bearer " + apiKey);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Accept", "application/json");
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = c.getOutputStream()) { out.write(bytes); }

            int code = c.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            String raw;
            try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                if (in == null) return "API_ERROR:استجابة فارغة من Groq.";
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) != -1) {
                    if (out.size() + n > 2 * 1024 * 1024) break;
                    out.write(buf, 0, n);
                }
                raw = new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
            JSONObject json = new JSONObject(raw);
            if (code < 200 || code >= 300) {
                JSONObject err = json.optJSONObject("error");
                String message = err == null ? ("HTTP " + code) : err.optString("message", "HTTP " + code);
                String retry = c.getHeaderField("retry-after");
                if (code == 429 && retry != null) message += " (retry-after: " + retry + "s)";
                return "API_ERROR:" + message + " (HTTP " + code + ")";
            }
            JSONArray choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) return "API_ERROR:لم يرجع Groq أي اختيار للإجابة.";
            JSONObject choice = choices.optJSONObject(0);
            JSONObject message = choice == null ? null : choice.optJSONObject("message");
            String answer = message == null ? "" : message.optString("content", "");
            if (answer.trim().isEmpty()) return "API_ERROR:وصل رد فارغ من Groq. جرّب نموذجاً آخر أو أعد المحاولة.";
            return answer.trim();
        } catch (java.net.SocketTimeoutException e) {
            return "API_ERROR:انتهت مهلة الاتصال بـ Groq. تحقق من الإنترنت وحاول مجدداً.";
        } catch (Exception e) {
            return "API_ERROR:" + (e.getMessage() == null ? "تعذر الاتصال بخدمة Groq." : e.getMessage());
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
