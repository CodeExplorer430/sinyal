#!/usr/bin/env python3
"""Small helper for the smoke tests: drives a window on a NESTED X display the way a person and a window manager would.
  python3 -I scripts/x11-window.py wait  TITLE SECONDS    until there is a top-level window whose title starts with TITLE
  python3 -I scripts/x11-window.py close TITLE            sends WM_DELETE_WINDOW, what a title-bar close button sends
  python3 -I scripts/x11-window.py click TITLE X Y        left click; negative values count from the right or bottom edge
Uses DISPLAY and refuses :0 and :1, so it can never touch a real desktop. Only libX11 and libXtst, through ctypes."""
import ctypes as c
import os
import sys
import time

display = os.environ.get("DISPLAY", "")
if display.split(".")[0].lstrip(":") in ("", "0", "1") or not display.startswith(":"):
    sys.exit(f"refusing display '{display}': a nested X server is required")
X = c.CDLL("libX11.so.6")
XTest = c.CDLL("libXtst.so.6")
Win, Ptr = c.c_ulong, c.c_void_p
X.XOpenDisplay.restype = Ptr
X.XDefaultRootWindow.argtypes, X.XDefaultRootWindow.restype = [Ptr], Win
X.XInternAtom.argtypes, X.XInternAtom.restype = [Ptr, c.c_char_p, c.c_int], c.c_ulong
X.XQueryTree.argtypes = [Ptr, Win, c.POINTER(Win), c.POINTER(Win), c.POINTER(c.POINTER(Win)), c.POINTER(c.c_uint)]
X.XGetTextProperty.argtypes = [Ptr, Win, Ptr, c.c_ulong]
X.XGetGeometry.argtypes = [Ptr, Win, c.POINTER(Win)] + [c.POINTER(c.c_int)] * 2 + [c.POINTER(c.c_uint)] * 4
X.XTranslateCoordinates.argtypes = [Ptr, Win, Win, c.c_int, c.c_int, c.POINTER(c.c_int), c.POINTER(c.c_int), c.POINTER(Win)]
X.XSendEvent.argtypes = [Ptr, Win, c.c_int, c.c_long, Ptr]
X.XSync.argtypes = [Ptr, c.c_int]
X.XQueryPointer.argtypes = [Ptr, Win] + [Ptr] * 7
XTest.XTestFakeMotionEvent.argtypes = [Ptr, c.c_int, c.c_int, c.c_int, c.c_ulong]
XTest.XTestFakeButtonEvent.argtypes = [Ptr, c.c_uint, c.c_int, c.c_ulong]


class ClientMessage(c.Structure):
    _fields_ = [("type", c.c_int), ("serial", c.c_ulong), ("send_event", c.c_int), ("display", Ptr), ("window", Win),
                ("message_type", c.c_ulong), ("format", c.c_int), ("data", c.c_long * 5), ("pad", c.c_long * 24)]


class TextProperty(c.Structure):
    _fields_ = [("value", c.c_char_p), ("encoding", c.c_ulong), ("format", c.c_int), ("nitems", c.c_ulong)]


dpy = X.XOpenDisplay(None)
if not dpy:
    sys.exit(f"cannot open {display}")
root = X.XDefaultRootWindow(dpy)


def geometry(window):
    r, x, y = Win(), c.c_int(), c.c_int()
    w, h, b, d = (c.c_uint() for _ in range(4))
    X.XGetGeometry(dpy, window, *map(c.byref, (r, x, y, w, h, b, d)))
    left, top, child = c.c_int(), c.c_int(), Win()
    X.XTranslateCoordinates(dpy, window, root, 0, 0, c.byref(left), c.byref(top), c.byref(child))
    return left.value, top.value, w.value, h.value


def pointer():
    r, child, x, y, wx, wy, mask = Win(), Win(), c.c_int(), c.c_int(), c.c_int(), c.c_int(), c.c_uint()
    X.XQueryPointer(dpy, root, *map(c.byref, (r, child, x, y, wx, wy, mask)))
    return x.value, y.value


def find(title):
    r, parent, kids, n = Win(), Win(), c.POINTER(Win)(), c.c_uint()
    X.XQueryTree(dpy, root, c.byref(r), c.byref(parent), c.byref(kids), c.byref(n))
    for i in range(n.value):
        name = TextProperty()   # the UTF-8 title: the older WM_NAME is empty when the app runs without a locale
        if X.XGetTextProperty(dpy, kids[i], c.byref(name), X.XInternAtom(dpy, b"_NET_WM_NAME", 0)) and (name.value or b"").startswith(title.encode()) and geometry(kids[i])[2] > 200:
            return kids[i]
    return None


action, title, *rest = sys.argv[1:]
if action == "wait":
    end = time.monotonic() + float(rest[0])
    while not find(title):
        if time.monotonic() > end:
            sys.exit(f"no window titled {title!r} within {rest[0]} s")
        time.sleep(0.2)
    sys.exit(0)
window = find(title) or sys.exit(f"no window titled {title!r}")
if action == "close":
    event = ClientMessage(type=33, window=window, message_type=X.XInternAtom(dpy, b"WM_PROTOCOLS", 0), format=32)
    event.data[0] = X.XInternAtom(dpy, b"WM_DELETE_WINDOW", 0)
    X.XSendEvent(dpy, window, 0, 0, c.byref(event))
elif action == "click":
    left, top, width, height = geometry(window)
    x, y = int(rest[0]), int(rest[1])
    aim = left + (x if x >= 0 else width + x), top + (y if y >= 0 else height + y)
    for _ in range(20):   # the real mouse moves this pointer too while it is over the nested window: aim again until it stays
        XTest.XTestFakeMotionEvent(dpy, -1, *aim, 0)
        X.XSync(dpy, 0)
        time.sleep(0.3)
        if pointer() == aim:
            break
    else:
        sys.exit("the pointer does not stay on its target: keep the real mouse off the nested window and run this again")
    for down in (1, 0):
        XTest.XTestFakeButtonEvent(dpy, 1, down, 0)
        X.XSync(dpy, 0)
        time.sleep(0.1)
else:
    sys.exit(__doc__)
X.XSync(dpy, 0)
