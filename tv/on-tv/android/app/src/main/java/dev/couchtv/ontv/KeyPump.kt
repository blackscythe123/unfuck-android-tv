package dev.couchtv.ontv

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent

/**
 * Runs on the TV as ADB's shell user, not inside the app: Adb.kt starts it once with
 * `CLASSPATH=<this APK> exec app_process /system/bin dev.couchtv.ontv.KeyPump` (KeyPumpRules.launch)
 * and then writes one line per key press ("k 22 0"). Each press is injected straight through
 * InputManager, the call `input keyevent` makes, without starting a new Java process every time.
 * Nothing but key lines is ever acted on (KeyPumpRules.parse).
 */
object KeyPump {
    @JvmStatic
    fun main(args: Array<String>) {
        val inject: (KeyEvent) -> Boolean = try {
            val im = Class.forName("android.hardware.input.InputManager").getDeclaredMethod("getInstance").invoke(null)
            val m = im.javaClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
            val send: (KeyEvent) -> Boolean = { e -> m.invoke(im, e, 0) as Boolean }   // 0: INJECT_INPUT_EVENT_MODE_ASYNC
            send
        } catch (e: Throwable) {
            println("couchtv-keypump-failed ${e.javaClass.simpleName}")
            return
        }
        println(KeyPumpRules.READY)
        System.out.flush()
        val input = System.`in`.bufferedReader()
        while (true) {
            val line = input.readLine() ?: break
            val text = KeyPumpRules.parseText(line)
            if (text != null) { runCatching { type(inject, text) }; continue }
            val (code, hold) = KeyPumpRules.parse(line) ?: continue
            runCatching { press(inject, code, hold) }
        }
    }

    /** What `input text` does: the virtual keyboard's key events for the text, shift included. */
    private fun type(inject: (KeyEvent) -> Boolean, text: String) {
        val events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.toCharArray()) ?: return
        for (e in events) inject(KeyEvent.changeTimeRepeat(e, SystemClock.uptimeMillis(), 0, e.flags or KeyEvent.FLAG_FROM_SYSTEM))
    }

    private fun press(inject: (KeyEvent) -> Boolean, code: Int, hold: Boolean) {
        val down = SystemClock.uptimeMillis()
        fun ev(action: Int, repeat: Int, flags: Int, at: Long) = KeyEvent(down, at, action, code, repeat, 0,
            KeyCharacterMap.VIRTUAL_KEYBOARD, 0, flags or KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD)
        inject(ev(KeyEvent.ACTION_DOWN, 0, 0, down))
        if (hold) {
            // what `input keyevent --longpress` sends: a repeat marked as a long press
            Thread.sleep(500)
            inject(ev(KeyEvent.ACTION_DOWN, 1, KeyEvent.FLAG_LONG_PRESS, SystemClock.uptimeMillis()))
        }
        inject(ev(KeyEvent.ACTION_UP, 0, 0, SystemClock.uptimeMillis()))
    }
}
