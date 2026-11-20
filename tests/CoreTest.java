package dev.suiyan.keyboard;
public class CoreTest {
    static void check(boolean b) { if (!b) throw new AssertionError(); }
    public static void main(String[] args) {
        check(Core.endpoint("https://example.com/v1/").equals("https://example.com/v1/chat/completions"));
        check(Core.endpoint("https://example.com/v1/chat/completions").equals("https://example.com/v1/chat/completions"));
        for (String s : new String[]{"http://example.com", "https://user:pw@example.com", "https://example.com/#x", "https://example.com/?key=x"}) {
            try { Core.endpoint(s); throw new AssertionError(s); } catch (IllegalArgumentException expected) { }
        }
        check(Core.prompt(new int[]{0,1,2,3,4,2}, "英语").contains("英语"));
        check(Core.prompt(new int[]{0,1,2,3,4,2}, "不翻译").contains("不得编造"));
        check(Core.sameTarget("a",1,2,"x","a",1,2,"x"));
        check(!Core.sameTarget("a",1,2,"x","b",1,2,"x"));
        check(!Core.sameTarget("a",1,2,"x","a",2,2,"x"));
        check(!Core.sameTarget("a",1,2,"x","a",1,2,"y"));
        System.out.println("CoreTest passed");
    }
}
