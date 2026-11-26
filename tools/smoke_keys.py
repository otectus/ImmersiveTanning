#!/usr/bin/env python3
"""Presses physical keys for the client smoke test (runClient -PsmokeTest -PrealKeys), through X11's XTEST extension.

Reads commands from standard input, one per line: "down <keysym>", "up <keysym>", "tap <keysym>", "release" (everything
that is down). Keysyms are X names: space, Right, bracketright, Escape. Nothing is pressed any more when it ends.
"""
import ctypes
import sys
import time

x11 = ctypes.CDLL("libX11.so.6")
xtst = ctypes.CDLL("libXtst.so.6")
x11.XOpenDisplay.restype = ctypes.c_void_p
x11.XOpenDisplay.argtypes = [ctypes.c_char_p]
x11.XStringToKeysym.restype = ctypes.c_ulong
x11.XStringToKeysym.argtypes = [ctypes.c_char_p]
x11.XKeysymToKeycode.argtypes = [ctypes.c_void_p, ctypes.c_ulong]
x11.XFlush.argtypes = [ctypes.c_void_p]
xtst.XTestFakeKeyEvent.argtypes = [ctypes.c_void_p, ctypes.c_uint, ctypes.c_int, ctypes.c_ulong]

display = x11.XOpenDisplay(None)
if not display:
    sys.exit("no X display")
held = set()


def key(name, down):
    code = x11.XKeysymToKeycode(display, x11.XStringToKeysym(name.encode()))
    if not code:
        sys.exit(f"no key for {name}")
    xtst.XTestFakeKeyEvent(display, code, 1 if down else 0, 0)
    x11.XFlush(display)
    (held.add if down else held.discard)(name)


try:
    for line in sys.stdin:
        command, _, name = line.strip().partition(" ")
        if command == "down":
            key(name, True)
        elif command == "up":
            key(name, False)
        elif command == "tap":
            key(name, True)
            time.sleep(0.06)
            key(name, False)
        elif command == "release":
            for each in list(held):
                key(each, False)
finally:
    for each in list(held):
        key(each, False)
