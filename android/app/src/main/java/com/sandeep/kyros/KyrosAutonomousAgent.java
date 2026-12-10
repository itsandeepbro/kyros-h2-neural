package com.sandeep.kyros;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

public class KyrosAutonomousAgent {
    public interface Listener {
        void onStep(String status);
        void onComplete(String finalReply);
    }

    private final Context context;
    private final KyrosMemory memory;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile boolean running = false;

    public KyrosAutonomousAgent(Context ctx, KyrosMemory memory) {
        this.context = ctx.getApplicationContext();
        this.memory = memory;
    }

    public void stop() {
        running = false;
    }

    public void execute(String prompt, Listener listener) {
        running = true;
        executor.execute(() -> {
            try {
                String low = prompt.toLowerCase(Locale.ROOT).trim();

                // 1. Explicit Memory Storage
                if (low.startsWith("remember ") || low.startsWith("save memory ")) {
                    String note = prompt.replaceFirst("(?i)^(remember|save memory)\\s+", "").trim();
                    memory.remember("User", note);
                    listener.onComplete("Saved to persistent memory: `" + note + "`");
                    return;
                }

                // 2. Autonomous Web Research
                if (low.startsWith("research ") || low.contains("web research") || low.startsWith("search web")) {
                    String result = KyrosResearcher.researchTopic(prompt, memory, listener::onStep);
                    listener.onComplete(result);
                    return;
                }

                // 3. YouTube Autonomous Subscribe Loop
                if (low.contains("youtube") && low.contains("subscribe")) {
                    runYouTubeSubscribeLoop(prompt, listener);
                    return;
                }

                // 4. Rapido Autonomous Ride Booking Loop
                if (low.contains("rapido")) {
                    runRapidoBookingLoop(prompt, listener);
                    return;
                }

                // 5. General Autonomous UI Action Loop (when task targets phone apps/UI)
                if (isMobileUiGoal(low)) {
                    runGeneralUiLoop(prompt, listener);
                    return;
                }

                // 6. Memory-Aware Conversational Response
                listener.onStep("Thinking with persistent memory...");
                String reply = askCloudOrOffline(prompt);
                listener.onComplete(reply);
            } catch (Exception e) {
                listener.onComplete("Task halted: " + e.getMessage());
            } finally {
                running = false;
            }
        });
    }

    private boolean isMobileUiGoal(String low) {
        return low.startsWith("open ") || low.startsWith("book ") || low.startsWith("click ")
            || low.startsWith("turn ") || low.startsWith("enable ") || low.startsWith("go to ")
            || low.contains("on my phone") || low.contains("automate");
    }

    private boolean ensureAccessibility(Listener listener) {
        if (KyrosAccessibilityService.isConnected()) return true;
        listener.onStep("Accessibility Service required — opening Android Settings...");
        Intent intent = new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        listener.onComplete("**Enable Kyros Accessibility Service** in Settings -> Installed Apps -> **Kyros**, then re-run your task.");
        return false;
    }

    private void runYouTubeSubscribeLoop(String prompt, Listener listener) throws InterruptedException {
        if (!ensureAccessibility(listener)) return;

        String channel = prompt
            .replaceAll("(?i)(subscribe to|subscribe|channel|on youtube|youtube|please)", "")
            .trim();
        if (channel.isEmpty()) channel = "ProBoiz 95";

        listener.onStep("Step 1: Launching YouTube search for '" + channel + "'...");
        Intent yt = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(channel)));
        yt.setPackage("com.google.android.youtube");
        yt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(yt);
        } catch (Exception e) {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(channel)));
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(web);
        }

        KyrosAccessibilityService svc = KyrosAccessibilityService.instance;
        int maxSteps = 10;
        for (int step = 2; step <= maxSteps && running; step++) {
            Thread.sleep(1900);
            if (svc == null) break;

            if (svc.hasTextOnScreen("Subscribed")) {
                memory.remember("Task", "Subscribed to YouTube channel: " + channel);
                listener.onComplete("**Job Finished** — Verified **Subscribed** to **" + channel + "** on YouTube.");
                return;
            }

            listener.onStep("Step " + step + "/" + maxSteps + ": Scanning YouTube UI for Subscribe button...");
            if (svc.clickText("Subscribe")) {
                Thread.sleep(1500);
                if (svc.hasTextOnScreen("Subscribed")) {
                    memory.remember("Task", "Subscribed to YouTube channel: " + channel);
                    listener.onComplete("**Job Finished** — Subscribed to **" + channel + "** on YouTube.");
                    return;
                }
            } else {
                // Tap channel title if Subscribe button is inside channel page
                svc.clickText(channel);
            }
        }
        listener.onComplete(running
            ? "Reached step limit on YouTube. Check screen to verify subscription status."
            : "Task stopped by user.");
    }

    private void runRapidoBookingLoop(String prompt, Listener listener) throws InterruptedException {
        if (!ensureAccessibility(listener)) return;

        String pickup = "";
        String drop = "";
        Matcher mFromTo = Pattern.compile("(?i)from\\s+(.+?)\\s+to\\s+(.+)$").matcher(prompt);
        Matcher mTo = Pattern.compile("(?i)\\bto\\s+(.+)$").matcher(prompt);
        if (mFromTo.find()) {
            pickup = mFromTo.group(1).trim();
            drop = mFromTo.group(2).trim();
        } else if (mTo.find()) {
            drop = mTo.group(1).trim();
        }
        boolean autoConfirm = prompt.toLowerCase(Locale.ROOT).contains("confirm");

        Intent launch = context.getPackageManager().getLaunchIntentForPackage("com.rapido.passenger");
        if (launch == null) {
            listener.onComplete("Rapido app (`com.rapido.passenger`) is not installed on this device.");
            return;
        }
        listener.onStep("Step 1: Launching Rapido...");
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(launch);

        KyrosAccessibilityService svc = KyrosAccessibilityService.instance;
        boolean dropEntered = false;
        boolean suggestionPicked = false;
        int maxSteps = 12;

        for (int step = 2; step <= maxSteps && running; step++) {
            Thread.sleep(2000);
            if (svc == null) break;

            if (!dropEntered && !drop.isEmpty()) {
                listener.onStep("Step " + step + ": Entering drop location '" + drop + "'...");
                if (svc.clickText("Where are you going") || svc.clickText("Drop") || svc.clickText("Search")) {
                    Thread.sleep(1000);
                    if (svc.typeText("", drop)) {
                        dropEntered = true;
                        continue;
                    }
                }
            }

            if (dropEntered && !suggestionPicked) {
                listener.onStep("Step " + step + ": Selecting matching destination...");
                if (svc.clickText(drop)) {
                    suggestionPicked = true;
                    continue;
                }
            }

            if (suggestionPicked) {
                if (prompt.toLowerCase(Locale.ROOT).contains("auto")) {
                    svc.clickText("Auto");
                } else {
                    svc.clickText("Bike");
                }
                if (autoConfirm && (svc.clickText("Book Bike") || svc.clickText("Book Auto") || svc.clickText("Confirm"))) {
                    memory.remember("Task", "Booked Rapido ride to " + drop);
                    listener.onComplete("**Job Finished** — Rapido ride confirmed to **" + drop + "**.");
                    return;
                }
                if (svc.hasTextOnScreen("Book Bike") || svc.hasTextOnScreen("Book Auto")) {
                    memory.remember("Task", "Prepared Rapido ride to " + drop);
                    listener.onComplete("**Ready on Rapido** — Route set to **" + drop + "**. Tap **Book** on screen (or include 'confirm' in your command for hands-free booking).");
                    return;
                }
            }
        }
        listener.onComplete(running
            ? "Rapido opened" + (drop.isEmpty() ? ". Specify destination like: `Book Rapido to Preet Vihar`." : " — check screen to complete booking.")
            : "Task stopped by user.");
    }

    private void runGeneralUiLoop(String goal, Listener listener) throws InterruptedException {
        if (!ensureAccessibility(listener)) return;

        // Direct app launch shortcut if user simply said "Open <App>"
        if (goal.toLowerCase(Locale.ROOT).startsWith("open ")) {
            String app = goal.substring(5).trim().toLowerCase(Locale.ROOT);
            String pkg = resolvePackage(app);
            if (pkg != null) {
                Intent i = context.getPackageManager().getLaunchIntentForPackage(pkg);
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(i);
                    listener.onComplete("Opened **" + app + "**.");
                    return;
                }
            }
        }

        String apiKey = memory.getGeminiKey();
        if (apiKey.isEmpty()) {
            listener.onComplete("Add your free **Gemini API Key** in **Settings (⚙)** to unlock open-ended multi-app screen navigation.");
            return;
        }

        KyrosAccessibilityService svc = KyrosAccessibilityService.instance;
        StringBuilder history = new StringBuilder();
        for (int step = 1; step <= 10 && running; step++) {
            Thread.sleep(1600);
            if (svc == null) break;
            String pkg = svc.getCurrentPackage();
            List<String> nodes = svc.dumpScreenLines();
            listener.onStep("Step " + step + "/10: Observing " + pkg + "...");

            String planPrompt = "You are an Android UI automation agent. Goal: " + goal + "\n"
                + "Current app: " + pkg + "\n"
                + "Visible screen elements:\n" + String.join("\n", nodes) + "\n"
                + "Previous steps:\n" + history + "\n"
                + "Reply ONLY with valid JSON: {\"action\":\"CLICK|TYPE|SCROLL|BACK|DONE\",\"target\":\"text to click\",\"text\":\"text to type\",\"summary\":\"short status\"}";

            String raw = callGemini(apiKey, planPrompt);
            try {
                String clean = raw.replaceAll("(?s)^```json\\s*|```$", "").trim();
                JSONObject cmd = new JSONObject(clean);
                String action = cmd.optString("action", "DONE").toUpperCase(Locale.ROOT);
                String target = cmd.optString("target", "");
                String text = cmd.optString("text", "");
                String summary = cmd.optString("summary", action);
                history.append("Step ").append(step).append(": ").append(summary).append("\n");

                if ("DONE".equals(action)) {
                    memory.remember("Task", goal);
                    listener.onComplete("**Job Finished** — " + summary);
                    return;
                } else if ("CLICK".equals(action)) {
                    svc.clickText(target);
                } else if ("TYPE".equals(action)) {
                    svc.typeText(target, text);
                } else if ("SCROLL".equals(action)) {
                    svc.swipeUp();
                } else if ("BACK".equals(action)) {
                    svc.goBack();
                }
            } catch (Exception e) {
                listener.onComplete("Completed step " + step + ": " + raw);
                return;
            }
        }
        listener.onComplete(running ? "Autonomous loop finished max steps." : "Stopped by user.");
    }

    private String resolvePackage(String name) {
        if (name.contains("youtube")) return "com.google.android.youtube";
        if (name.contains("rapido")) return "com.rapido.passenger";
        if (name.contains("whatsapp")) return "com.whatsapp";
        if (name.contains("chrome")) return "com.android.chrome";
        if (name.contains("settings")) return "com.android.settings";
        return null;
    }

    private String askCloudOrOffline(String prompt) {
        String apiKey = memory.getGeminiKey();
        if (apiKey.isEmpty()) {
            return "**Kyros Offline Core Ready**\n\n"
                + "• **Mobile Automation:** `Subscribe to ProBoiz 95 on YouTube`, `Book Rapido to Preet Vihar`\n"
                + "• **Web Research:** `Research Google Willow quantum chip`\n"
                + "• **Memory:** `Remember my exam starts in February`\n\n"
                + "Add a Gemini API key in **⚙** for full AI reasoning.";
        }
        String sys = "You are KYROS, a concise personal AI assistant. User Memory:\n" + memory.getContextSummary() + "\nUser: " + prompt;
        return callGemini(apiKey, sys);
    }

    private String callGemini(String apiKey, String prompt) {
        try {
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + apiKey);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);

            JSONObject part = new JSONObject().put("text", prompt);
            JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
            JSONObject body = new JSONObject().put("contents", new JSONArray().put(content));

            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                JSONObject res = new JSONObject(sb.toString());
                return res.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                    .getJSONObject(0).getString("text");
            }
        } catch (Exception e) {
            return "Network/API error: " + e.getMessage();
        }
    }
}
