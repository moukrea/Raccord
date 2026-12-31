package dev.cadence.tv;

import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Window;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.function.IntConsumer;

/** Watch only the host's own remote presses. All input goes to the host unchanged. */
final class InputWatch {
    private final Window window;
    private final Window.Callback original, wrapper;

    InputWatch(Window window, IntConsumer cancel) {
        this.window = window;
        original = window.getCallback();
        if (original == null) throw new IllegalStateException();
        wrapper = (Window.Callback) Proxy.newProxyInstance(InputWatch.class.getClassLoader(),
                new Class<?>[]{Window.Callback.class}, (proxy, method, args) -> {
                    if (args != null && args.length == 1 && (args[0] instanceof KeyEvent
                            && method.getName().equals("dispatchKeyEvent")
                            && ((KeyEvent) args[0]).getAction() == KeyEvent.ACTION_DOWN
                            && ((KeyEvent) args[0]).getRepeatCount() == 0
                            || args[0] instanceof MotionEvent && method.getName().equals("dispatchTouchEvent")
                            && ((MotionEvent) args[0]).getActionMasked() == MotionEvent.ACTION_DOWN)) {
                        try {
                            cancel.accept(args[0] instanceof KeyEvent ? ((KeyEvent) args[0]).getKeyCode() : 0);
                        } catch (RuntimeException | LinkageError ignored) {}
                    }
                    try {
                        return method.invoke(original, args);
                    } catch (InvocationTargetException problem) {
                        throw problem.getCause();
                    }
                });
        window.setCallback(wrapper);
    }

    void close() {
        if (window.getCallback() == wrapper) window.setCallback(original);
    }
}
