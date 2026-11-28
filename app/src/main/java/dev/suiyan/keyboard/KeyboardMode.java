package dev.suiyan.keyboard;

final class KeyboardMode {
    enum Layout { NINE, QWERTY, HANDWRITING }
    enum Panel { KEYS, LAYOUTS, TOOLS, AI, NUMBERS, SYMBOLS, PHRASES }

    private Layout layout = Layout.NINE;
    private Panel panel = Panel.KEYS;

    KeyboardMode(String savedLayout) {
        if (savedLayout != null) {
            try { layout = Layout.valueOf(savedLayout); }
            catch (IllegalArgumentException ignored) { }
        }
    }

    Layout layout() { return layout; }
    Panel panel() { return panel; }
    void open(Panel panel) { this.panel = panel; }
    void closePanel() { panel = Panel.KEYS; }
    void choose(Layout next) {
        layout = next;
        closePanel();
    }
}
