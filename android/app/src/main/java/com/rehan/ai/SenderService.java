package com.rehan.ai;

import android.accessibilityservice.AccessibilityService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

/** Types one confirmed message into an Instagram chat and presses Send. */
public class SenderService extends AccessibilityService {
    private static String user;
    private static String message;
    private static long expires;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean working;

    static void arm(String toUser, String text) {
        user = toUser;
        message = text;
        expires = SystemClock.elapsedRealtime() + 20000;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (message == null || working) return;
        if (SystemClock.elapsedRealtime() > expires) {
            message = null;
            return;
        }
        working = true;
        // Give the chat a moment to finish loading.
        handler.postDelayed(this::type, 1500);
    }

    private void type() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        AccessibilityNodeInfo box = root == null ? null : findBox(root);
        if (message == null || box == null || SystemClock.elapsedRealtime() > expires) {
            working = false;
            return;
        }
        Bundle text = new Bundle();
        text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, message);
        if (!box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text)) {
            working = false;
            return;
        }
        handler.postDelayed(this::press, 900);
    }

    private void press() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        working = false;
        if (root == null || message == null) return;
        // Send only if the open chat shows the expected username, to avoid a wrong recipient.
        if (!shows(root, user)) {
            say("चैट पक्की नहीं हुई। देखकर Send खुद दबाओ।");
        } else {
            AccessibilityNodeInfo send = findSend(root);
            while (send != null && !send.isClickable()) send = send.getParent();
            if (send == null || !send.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                say("Send बटन नहीं मिला, खुद दबाओ।");
            }
        }
        message = null;
    }

    private void say(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    private AccessibilityNodeInfo findBox(AccessibilityNodeInfo node) {
        if (node.isEditable()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            AccessibilityNodeInfo found = child == null ? null : findBox(child);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean is(CharSequence value, String wanted) {
        return value != null && value.toString().trim().equalsIgnoreCase(wanted);
    }

    private boolean shows(AccessibilityNodeInfo node, String name) {
        if (!node.isEditable() && (is(node.getText(), name) || is(node.getContentDescription(), name))) return true;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null && shows(child, name)) return true;
        }
        return false;
    }

    private AccessibilityNodeInfo findSend(AccessibilityNodeInfo node) {
        if (!node.isEditable() && (is(node.getText(), "Send") || is(node.getContentDescription(), "Send")
                || is(node.getText(), "भेजें") || is(node.getContentDescription(), "भेजें"))) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            AccessibilityNodeInfo found = child == null ? null : findSend(child);
            if (found != null) return found;
        }
        return null;
    }

    @Override
    public void onInterrupt() {
        message = null;
    }
}
