package dev.suiyan.keyboard;

public final class KeyboardModeTest {
    public static void main(String[] args) {
        KeyboardMode state = new KeyboardMode(null);
        check(state.layout() == KeyboardMode.Layout.NINE, "default nine-key");
        state.choose(KeyboardMode.Layout.QWERTY);
        state.open(KeyboardMode.Panel.AI);
        state.closePanel();
        check(state.layout() == KeyboardMode.Layout.QWERTY, "AI must preserve layout");
        check(state.panel() == KeyboardMode.Panel.KEYS, "return to typing");
        state.open(KeyboardMode.Panel.TOOLS);
        state.choose(KeyboardMode.Layout.HANDWRITING);
        check(state.panel() == KeyboardMode.Panel.KEYS, "choosing a layout closes the menu");
        check(new KeyboardMode(state.layout().name()).layout() == KeyboardMode.Layout.HANDWRITING, "restore layout");
        check(new KeyboardMode("invalid").layout() == KeyboardMode.Layout.NINE, "fallback for old preferences");
        System.out.println("KeyboardModeTest passed");
    }

    private static void check(boolean condition, String scenario) {
        if (!condition) throw new AssertionError(scenario);
    }
}
