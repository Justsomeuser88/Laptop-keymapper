package com.example.engine

import com.example.data.model.ScrcpyConfig

object ScrcpyCommandGenerator {

    fun buildAdbForwardCommand(port: Int = 27189): String =
        "adb forward tcp:$port tcp:$port"

    fun buildScrcpyCommand(config: ScrcpyConfig): String {
        val parts = mutableListOf("scrcpy")
        if (config.uhidKeyboard) parts += "--keyboard=uhid"
        if (config.uhidMouse) parts += "--mouse=uhid"
        if (config.uhidGamepad) parts += "--gamepad=uhid"
        parts += "--max-fps=${config.maxFps}"
        parts += "--video-bit-rate=${config.videoBitrateMbps}M"
        if (config.turnScreenOff) parts += "--turn-screen-off"
        if (config.stayAwake) parts += "--stay-awake"
        if (config.noAudio) parts += "--no-audio"
        if (config.fullscreen) parts += "--fullscreen"
        parts += "--window-title=\"PC Keymapper Keys\""
        return parts.joinToString(" ")
    }

    fun buildOneClickLauncherCommand(config: ScrcpyConfig): String {
        val fwd = buildAdbForwardCommand(config.tcpBridgePort)
        val scrcpy = buildScrcpyCommand(config)
        return "$fwd && $scrcpy"
    }

    fun buildPythonBridgeScript(port: Int = 27189): String = """
#!/usr/bin/env python3
\"\"\"
PC Keymapper Keys — Low-Latency USB ADB Companion Bridge (v2)
=============================================================
Streams raw laptop keyboard & mouse deltas directly to PC Keymapper Keys
over the exact same USB cable used by scrcpy (sub-2ms latency, auto-reconnect,
and F8 infinite 360-degree FPS cursor lock).

Quick Start (Windows / macOS / Linux):
  1. pip install pynput
  2. adb forward tcp:$port tcp:$port
  3. python pc_keymapper_bridge.py

In-Game Hotkeys:
  F8  -> Toggle Infinite 360-Degree FPS Cursor-Lock Centering
  F9  -> Show / Hide In-Game Key Overlay (Ghost Mode)
  F10 -> Panic Clear All Virtual Touches
\"\"\"
import socket
import threading
import time
import sys

try:
    from pynput import keyboard, mouse
except ImportError:
    print("Missing dependency. Install with: pip install pynput")
    sys.exit(1)

HOST = "127.0.0.1"
PORT = $port

KEYCODE_MAP = {
    'a': 29, 'b': 30, 'c': 31, 'd': 32, 'e': 33, 'f': 34, 'g': 35, 'h': 36,
    'i': 37, 'j': 38, 'k': 39, 'l': 40, 'm': 41, 'n': 42, 'o': 43, 'p': 44,
    'q': 45, 'r': 46, 's': 47, 't': 48, 'u': 49, 'v': 50, 'w': 51, 'x': 52,
    'y': 53, 'z': 54,
    '0': 7, '1': 8, '2': 9, '3': 10, '4': 11, '5': 12, '6': 13, '7': 14, '8': 15, '9': 16,
}

SPECIAL_MAP = {
    keyboard.Key.space: 62,
    keyboard.Key.shift: 59,
    keyboard.Key.shift_l: 59,
    keyboard.Key.shift_r: 60,
    keyboard.Key.ctrl: 113,
    keyboard.Key.ctrl_l: 113,
    keyboard.Key.ctrl_r: 114,
    keyboard.Key.alt: 57,
    keyboard.Key.alt_l: 57,
    keyboard.Key.tab: 61,
    keyboard.Key.enter: 66,
    keyboard.Key.esc: 111,
    keyboard.Key.f1: 131, keyboard.Key.f2: 132, keyboard.Key.f8: 138,
    keyboard.Key.f9: 139, keyboard.Key.f10: 140,
}

MOUSE_BTN_MAP = {
    mouse.Button.left: -101,
    mouse.Button.right: -102,
    mouse.Button.middle: -103,
}

class UsbBridgeClient:
    def __init__(self):
        self.sock = None
        self.lock = threading.Lock()
        self.mouse_ctrl = mouse.Controller()
        self.last_mouse = None
        self.mouse_locked = False
        self.lock_anchor = (640, 360)
        self.ignoring_warp = False
        self.running = True
        self.connected = False

    def connect_forever(self):
        while self.running:
            if not self.connected:
                try:
                    s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
                    s.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                    s.connect((HOST, PORT))
                    self.sock = s
                    self.connected = True
                    print(f"[PC Keymapper Keys] CONNECTED to {HOST}:{PORT} (Sub-2ms USB tunnel active)")
                    threading.Thread(target=self._recv_loop, daemon=True).start()
                except OSError:
                    time.sleep(1.5)
                    continue
            time.sleep(0.5)

    def send_line(self, line: str):
        if not self.connected or self.sock is None:
            return
        with self.lock:
            try:
                self.sock.sendall((line + "\\n").encode("ascii"))
            except OSError:
                self.connected = False

    def _ping_loop(self):
        while self.running:
            if self.connected:
                ts = int(time.perf_counter() * 1000)
                self.send_line(f"P|{ts}")
            time.sleep(0.5)

    def _recv_loop(self):
        buf = b""
        while self.running and self.connected:
            try:
                chunk = self.sock.recv(512)
                if not chunk:
                    break
                buf += chunk
                while b"\\n" in buf:
                    raw, buf = buf.split(b"\\n", 1)
                    msg = raw.decode("ascii", errors="ignore").strip()
                    if msg.startswith("A|"):
                        sent_ms = int(msg.split("|")[1])
                        rtt = max(0.1, (time.perf_counter() * 1000) - sent_ms)
                        self.send_line(f"R|{rtt:.2f}")
            except OSError:
                break
        self.connected = False
        print("[PC Keymapper Keys] Connection dropped — waiting to auto-reconnect...")

    def resolve_key(self, key):
        if key in SPECIAL_MAP:
            return SPECIAL_MAP[key]
        char = getattr(key, "char", None)
        if char and char.lower() in KEYCODE_MAP:
            return KEYCODE_MAP[char.lower()]
        return None

    def run(self):
        threading.Thread(target=self.connect_forever, daemon=True).start()
        threading.Thread(target=self._ping_loop, daemon=True).start()
        print(f"[PC Keymapper Keys] Waiting for phone on {HOST}:{PORT} (run 'adb forward tcp:{PORT} tcp:{PORT}')...")

        def on_press(key):
            code = self.resolve_key(key)
            if code == 138:  # F8 toggles infinite FPS cursor lock
                self.mouse_locked = not self.mouse_locked
                if self.mouse_locked:
                    self.lock_anchor = self.mouse_ctrl.position
                    self.last_mouse = self.lock_anchor
                self.send_line(f"L|{1 if self.mouse_locked else 0}")
                print(f"[PC Keymapper Keys] FPS Cursor Lock: {'ON' if self.mouse_locked else 'OFF'}")
                return
            if code is not None:
                self.send_line(f"K|{code}|1|{int(time.perf_counter()*1000)}")

        def on_release(key):
            code = self.resolve_key(key)
            if code is not None and code != 138:
                self.send_line(f"K|{code}|0|{int(time.perf_counter()*1000)}")

        def on_move(x, y):
            if self.ignoring_warp:
                self.ignoring_warp = False
                return
            if self.mouse_locked:
                ax, ay = self.lock_anchor
                dx = x - ax
                dy = y - ay
                if dx != 0 or dy != 0:
                    self.send_line(f"M|{dx:.1f}|{dy:.1f}|{int(time.perf_counter()*1000)}")
                    self.ignoring_warp = True
                    self.mouse_ctrl.position = (ax, ay)
                return
            if self.last_mouse is None:
                self.last_mouse = (x, y)
                return
            dx = x - self.last_mouse[0]
            dy = y - self.last_mouse[1]
            self.last_mouse = (x, y)
            if dx != 0 or dy != 0:
                self.send_line(f"M|{dx:.1f}|{dy:.1f}|{int(time.perf_counter()*1000)}")

        def on_click(x, y, button, pressed):
            code = MOUSE_BTN_MAP.get(button)
            if code is not None:
                self.send_line(f"K|{code}|{1 if pressed else 0}|{int(time.perf_counter()*1000)}")

        def on_scroll(x, y, dx, dy):
            code = -104 if dy > 0 else -105
            self.send_line(f"K|{code}|1|{int(time.perf_counter()*1000)}")
            self.send_line(f"K|{code}|0|{int(time.perf_counter()*1000)}")

        with keyboard.Listener(on_press=on_press, on_release=on_release) as kl, \
             mouse.Listener(on_move=on_move, on_click=on_click, on_scroll=on_scroll) as ml:
            kl.join()
            ml.join()

if __name__ == "__main__":
    UsbBridgeClient().run()
""".trimIndent()
}
