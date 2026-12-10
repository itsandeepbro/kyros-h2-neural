package com.sandeep.kyros;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class KyrosAccessibilityService extends AccessibilityService {
    public static volatile KyrosAccessibilityService instance;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Event stream available; active node queries run on demand via getRootInActiveWindow()
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    public static boolean isConnected() {
        return instance != null;
    }

    public String getCurrentPackage() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && root.getPackageName() != null) {
            return root.getPackageName().toString();
        }
        return "unknown";
    }

    public List<String> dumpScreenLines() {
        List<String> out = new ArrayList<>();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return out;
        collectNodes(root, out, 0);
        return out;
    }

    private void collectNodes(AccessibilityNodeInfo node, List<String> out, int depth) {
        if (node == null || depth > 22 || out.size() >= 65) return;
        CharSequence t = node.getText();
        CharSequence d = node.getContentDescription();
        String label = t != null ? t.toString().trim() : (d != null ? d.toString().trim() : "");
        if (!label.isEmpty() || node.isEditable()) {
            Rect r = new Rect();
            node.getBoundsInScreen(r);
            String tag = node.isEditable() ? "[INPUT]" : (node.isClickable() ? "[BTN]" : "[TXT]");
            out.add(tag + " " + label + " @(" + r.centerX() + "," + r.centerY() + ")");
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectNodes(node.getChild(i), out, depth + 1);
        }
    }

    public boolean hasTextOnScreen(String query) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        return findNodeByText(root, query.toLowerCase(Locale.ROOT), false) != null;
    }

    public boolean clickText(String query) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo target = findNodeByText(root, query.toLowerCase(Locale.ROOT), false);
        if (target == null) return false;

        AccessibilityNodeInfo cursor = target;
        while (cursor != null) {
            if (cursor.isClickable()) {
                if (cursor.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true;
                }
            }
            cursor = cursor.getParent();
        }
        Rect bounds = new Rect();
        target.getBoundsInScreen(bounds);
        if (bounds.width() > 0 && bounds.height() > 0) {
            tap(bounds.centerX(), bounds.centerY());
            return true;
        }
        return false;
    }

    public boolean typeText(String hintQuery, String value) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo input = null;
        if (hintQuery != null && !hintQuery.isEmpty()) {
            input = findNodeByText(root, hintQuery.toLowerCase(Locale.ROOT), true);
        }
        if (input == null) {
            input = findFirstEditable(root);
        }
        if (input == null) return false;

        input.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        input.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
        return input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    private AccessibilityNodeInfo findNodeByText(AccessibilityNodeInfo node, String q, boolean editableOnly) {
        if (node == null) return null;
        String text = node.getText() != null ? node.getText().toString().toLowerCase(Locale.ROOT) : "";
        String desc = node.getContentDescription() != null ? node.getContentDescription().toString().toLowerCase(Locale.ROOT) : "";
        boolean match = text.contains(q) || desc.contains(q);
        if (match && (!editableOnly || node.isEditable())) {
            return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findNodeByText(node.getChild(i), q, editableOnly);
            if (found != null) return found;
        }
        return null;
    }

    private AccessibilityNodeInfo findFirstEditable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable() && node.isVisibleToUser()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findFirstEditable(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }

    public void tap(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(p, 0, 60);
        dispatchGesture(new GestureDescription.Builder().addStroke(stroke).build(), null, null);
    }

    public void swipeUp() {
        int h = getResources().getDisplayMetrics().heightPixels;
        int w = getResources().getDisplayMetrics().widthPixels;
        Path p = new Path();
        p.moveTo(w * 0.5f, h * 0.72f);
        p.lineTo(w * 0.5f, h * 0.28f);
        GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(p, 0, 320);
        dispatchGesture(new GestureDescription.Builder().addStroke(stroke).build(), null, null);
    }

    public void goBack() {
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    public void goHome() {
        performGlobalAction(GLOBAL_ACTION_HOME);
    }
}
