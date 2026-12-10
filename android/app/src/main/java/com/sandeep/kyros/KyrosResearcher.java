package com.sandeep.kyros;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

public class KyrosResearcher {

    public interface ProgressCallback {
        void onProgress(String status);
    }

    public static String researchTopic(String query, KyrosMemory memory, ProgressCallback cb) {
        try {
            String cleanQuery = query
                .replaceAll("(?i)^(research|search web for|find info on|web research)\\s+", "")
                .trim();
            if (cleanQuery.isEmpty()) cleanQuery = query;

            cb.onProgress("Searching live web knowledge base for: " + cleanQuery);
            String encoded = URLEncoder.encode(cleanQuery, "UTF-8");

            // Step 1: Wikipedia Search API
            String searchUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch="
                + encoded + "&utf8=1&format=json&srlimit=3";
            JSONObject searchJson = new JSONObject(httpGet(searchUrl));
            JSONArray results = searchJson.getJSONObject("query").getJSONArray("search");

            StringBuilder report = new StringBuilder();
            report.append("**Autonomous Web Research: ").append(cleanQuery).append("**\n\n");

            if (results.length() > 0) {
                for (int i = 0; i < Math.min(2, results.length()); i++) {
                    String title = results.getJSONObject(i).getString("title");
                    cb.onProgress("Reading source " + (i + 1) + ": " + title);
                    String extractUrl = "https://en.wikipedia.org/w/api.php?action=query&prop=extracts&exintro=1&explaintext=1&titles="
                        + URLEncoder.encode(title, "UTF-8") + "&format=json";
                    JSONObject extJson = new JSONObject(httpGet(extractUrl));
                    JSONObject pages = extJson.getJSONObject("query").getJSONObject("pages");
                    String pageId = pages.keys().next();
                    String extract = pages.getJSONObject(pageId).optString("extract", "").trim();
                    if (extract.length() > 420) {
                        extract = extract.substring(0, 420) + "...";
                    }
                    if (!extract.isEmpty()) {
                        report.append("**").append(title).append("**\n").append(extract).append("\n\n");
                    }
                }
            }

            // Step 2: DuckDuckGo Instant Answer fallback/supplement
            cb.onProgress("Cross-checking instant summary...");
            String ddgUrl = "https://api.duckduckgo.com/?q=" + encoded + "&format=json&no_html=1&skip_disambig=1";
            JSONObject ddg = new JSONObject(httpGet(ddgUrl));
            String abs = ddg.optString("AbstractText", "").trim();
            if (!abs.isEmpty() && report.indexOf(abs.substring(0, Math.min(40, abs.length()))) == -1) {
                report.append("**Quick Summary**\n").append(abs).append("\n");
            }

            String finalOutput = report.toString().trim();
            if (finalOutput.equals("**Autonomous Web Research: " + cleanQuery + "**")) {
                finalOutput += "\nNo direct encyclopedia summary found. Try a more specific topic or add a Gemini API key in Settings for deep synthesis.";
            } else {
                memory.remember("Research", cleanQuery + " -> " + finalOutput.replace("\n", " ").substring(0, Math.min(220, finalOutput.length())));
            }
            return finalOutput;
        } catch (Exception e) {
            return "Web research error: " + e.getMessage();
        }
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "KyrosAndroidAgent/2.0");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            return sb.toString();
        }
    }
}
