package com.sandeep.kyros;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

public class KyrosMemory {
    private final SharedPreferences prefs;
    private static final String KEY_ITEMS = "memory_items_v2";
    private static final String KEY_GEMINI = "gemini_api_key";

    public KyrosMemory(Context ctx) {
        this.prefs = ctx.getApplicationContext().getSharedPreferences("kyros_store", Context.MODE_PRIVATE);
    }

    public synchronized void remember(String category, String content) {
        try {
            JSONArray arr = getItemsArray();
            JSONObject obj = new JSONObject();
            obj.put("cat", category);
            obj.put("text", content.trim());
            obj.put("ts", new SimpleDateFormat("dd MMM HH:mm", Locale.ROOT).format(new Date()));
            arr.put(obj);
            while (arr.length() > 40) {
                arr.remove(0);
            }
            prefs.edit().putString(KEY_ITEMS, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public synchronized JSONArray getItemsArray() {
        try {
            return new JSONArray(prefs.getString(KEY_ITEMS, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public synchronized String getContextSummary() {
        JSONArray arr = getItemsArray();
        if (arr.length() == 0) return "No saved user memories yet.";
        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, arr.length() - 12);
        for (int i = start; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) {
                sb.append("- [").append(o.optString("cat")).append("] ")
                  .append(o.optString("text")).append("\n");
            }
        }
        return sb.toString();
    }

    public synchronized void clearAll() {
        prefs.edit().remove(KEY_ITEMS).apply();
    }

    public void setGeminiKey(String key) {
        prefs.edit().putString(KEY_GEMINI, key == null ? "" : key.trim()).apply();
    }

    public String getGeminiKey() {
        return prefs.getString(KEY_GEMINI, "");
    }
}
