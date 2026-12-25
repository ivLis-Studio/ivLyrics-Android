package android.view.accessibility;

public abstract class AccessibilityNodeProvider {
    public AccessibilityNodeInfo createAccessibilityNodeInfo(int virtualViewId) { return null; }
    public boolean performAction(int virtualViewId, int action, android.os.Bundle arguments) { return false; }
    public AccessibilityNodeInfo findFocus(int focus) { return null; }
}
