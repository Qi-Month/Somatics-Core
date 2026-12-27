package top.matcha.somatics.api;

/**
 * 注册层自检使用的断言工具（不依赖第三方测试框架）。
 */
public final class CheckSupport {

    private int count;

    public void check(boolean condition, String message) {
        count++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public void equal(Object expected, Object actual, String message) {
        count++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }

    public <T extends Throwable> T expectThrows(Class<T> type, Runnable action, String message) {
        count++;
        try {
            action.run();
        } catch (Throwable thrown) {
            if (type.isInstance(thrown)) {
                return type.cast(thrown);
            }
            throw new AssertionError(message + ": expected " + type.getSimpleName() + " but got " + thrown, thrown);
        }
        throw new AssertionError(message + ": expected " + type.getSimpleName() + " but nothing was thrown");
    }

    public int count() {
        return count;
    }
}
