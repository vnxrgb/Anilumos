#!/usr/bin/env python3
"""Bounded, real-device TV smoke probe. Missing targets are reported, never assumed passed."""
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

OUT = pathlib.Path("tv-ui-results")
OUT.mkdir(exist_ok=True)
PACKAGE = "com.anilumos.app.debug"
COMPONENT = PACKAGE + "/com.anilili.MainActivity"
rows = []
counter = 0
EXTENDED = "--extended" in sys.argv[1:]

def adb(*args, timeout=25, check=True):
    result = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    if check and result.returncode:
        raise RuntimeError(result.stderr.decode(errors="replace"))
    return result.stdout

def key(name, delay=.45):
    adb("shell", "input", "keyevent", "KEYCODE_" + name)
    time.sleep(delay)

def tree():
    path = "/sdcard/anilumos-ui.xml"
    # Never mistake a previous window's XML for the current one after a failed dump.
    adb("shell", "rm", "-f", path, timeout=4)
    adb("shell", "uiautomator", "dump", path, timeout=9)
    return ET.fromstring(adb("exec-out", "cat", path, timeout=4))

def wait_tree(predicate=lambda root: True, attempts=3):
    root = ET.Element("hierarchy")
    for _ in range(attempts):
        try:
            root = tree()
        except (ET.ParseError, RuntimeError, subprocess.TimeoutExpired):
            root = ET.Element("hierarchy")
        if len(root) and predicate(root):
            break
        time.sleep(1)
    return root

def snapshot(name, wait=1, expected=None):
    global counter
    time.sleep(wait)
    counter += 1
    png = adb("exec-out", "screencap", "-p")
    if not png.startswith(b"\x89PNG"):
        raise RuntimeError("Invalid screencap")
    error = None
    try:
        root = tree()
    except (ET.ParseError, RuntimeError, subprocess.TimeoutExpired) as exc:
        error = str(exc)
        root = ET.Element("hierarchy")
    if expected is not None and (error is not None or not expected(root)):
        name = "unverified-" + name
    stem = OUT / ("%02d-%s" % (counter, name))
    stem.with_suffix(".png").write_bytes(png)
    if error is None:
        stem.with_suffix(".xml").write_bytes(ET.tostring(root, encoding="utf-8"))
    else:
        stem.with_suffix(".txt").write_text(error)
    return root

def label(node):
    return (node.get("text", "") + " " + node.get("content-desc", "")).strip()

def matches(node, target):
    return bool(re.search(target, label(node), re.I))

def contains(root, target):
    return any(matches(n, target) for n in root.iter("node"))

TOUR = r"^what['’]s new\s*·"
PROFILE = r"who.s watching|^your name$|pick a picture|lock your profile|^skip for now$"

def home_visible(root):
    return not contains(root, TOUR) and not contains(root, PROFILE) and (
        contains(root, r"^Top\s*10\s+Trending(?: Anime)?$|Spotlight\s*·|Featured")
        or (contains(root, r"^Watch now$|^Continue Episode") and contains(root, r"^More info$|^Details$"))
    )

def settings_visible(root):
    return not contains(root, TOUR) and contains(root, r"^Appearance$") and (
        contains(root, r"^Content$|^Accounts & sync$|^Version, updates")
    )

def dismiss_tour(root):
    if not contains(root, TOUR):
        return root
    key("BACK", .8)
    root = wait_tree(lambda ui: not contains(ui, TOUR), attempts=2)
    if contains(root, TOUR):
        mode = select(r"^Skip$", max_moves=2, tap_fallback=True)
        root = wait_tree(lambda ui: not contains(ui, TOUR), attempts=2)
    else:
        mode = "Back"
    ok = bool(len(root)) and not contains(root, TOUR)
    record("Dismiss What's New", "PASS" if ok else "FAIL", mode or "Skip not reachable")
    return root

def capture_screen(name, predicate, root):
    if predicate(root) and predicate(snapshot(name, wait=0, expected=predicate)):
        record(name, "PASS", "Screen-specific accessibility markers confirmed")
        return True
    snapshot("blocked-before-" + name, wait=0)
    record(name, "FAIL", "Screen-specific markers not confirmed; see blocked frame")
    return False

def focus_label(root):
    return " | ".join(label(n) for n in root.iter("node") if n.get("focused") == "true")

def record(name, status, detail):
    rows.append((name, status, detail.replace("|", "/").replace("\n", " ")[:220]))
    print(name, status, detail, flush=True)

def select(target, max_moves=10, tap_fallback=False):
    """Attempt real D-pad selection first; fallback is explicitly recorded as touch."""
    root = wait_tree(attempts=2)
    for direction in ["DOWN", "RIGHT", "UP", "LEFT"]:
        for _ in range(max(1, max_moves // 4)):
            focused = [n for n in root.iter("node") if n.get("focused") == "true"]
            if any(matches(n, target) or contains(n, target) for n in focused):
                key("DPAD_CENTER")
                return "D-pad"
            key("DPAD_" + direction)
            root = wait_tree(attempts=1)
    focused = (n for n in root.iter("node") if n.get("focused") == "true")
    if any(matches(n, target) or contains(n, target) for n in focused):
        key("DPAD_CENTER")
        return "D-pad"
    if tap_fallback:
        for n in root.iter("node"):
            if matches(n, target):
                bounds = list(map(int, re.findall(r"\d+", n.get("bounds", ""))))
                if n.get("enabled") != "false" and len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
                    adb("shell", "input", "tap", str((bounds[0]+bounds[2])//2), str((bounds[1]+bounds[3])//2))
                    time.sleep(1)
                    return "touch fallback (not a D-pad pass)"
    return None

def alive():
    return bool(adb("shell", "pidof", PACKAGE, check=False).strip())

def foreground():
    state = adb("shell", "dumpsys", "activity", "activities", check=False).decode(errors="replace")
    return any(PACKAGE in line for line in state.splitlines() if "ResumedActivity" in line or "topResumedActivity" in line)

def launch():
    adb("shell", "am", "start", "-W", "-n", COMPONENT)
    time.sleep(5)

def reach(target, name, expected=None):
    mode = select(target, tap_fallback=True)
    root = snapshot(name)
    ok = bool(mode and (not expected or contains(root, expected)))
    record(name, "REACHED" if ok else "NOT VERIFIED", (mode or "target not reachable") + "; focused: " + focus_label(root))
    return ok

def main():
    launch()
    start = snapshot("startup")
    record("Launch", "PASS" if alive() and foreground() else "FAIL", "Process and foreground activity checked")
    if not alive() or not foreground():
        return
    start = dismiss_tour(start if len(start) else wait_tree())
    if not len(start) or contains(start, TOUR):
        snapshot("blocked-at-launch")
        record("Home", "FAIL", "Could not read the foreground UI or dismiss the tour")
        return
    if contains(start, "who.s watching|your name"):
        # A synthetic name only. Capture the keyboard with text still visible, before dismissing.
        key("DPAD_CENTER", 1)
        adb("shell", "input", "text", "TVSmoke")
        snapshot("setup-keyboard", 1)
        record("Keyboard visibility", "REVIEW", "Inspect screenshot; no assertion of visual overlap")
        key("BACK")
        if not reach(r"^Next$", "setup-next", "pick a picture"):
            # IME Done may have advanced the wizard already.
            snapshot("setup-after-next")
        if contains(tree(), "pick a picture"):
            reach(r"TVSmoke", "setup-avatar", "lock your profile|optional")
        if contains(tree(), "lock your profile|optional"):
            reach(r"^Skip$", "setup-pin-skip")
        if EXTENDED and contains(tree(), "Use my phone|Sign in with AniList|Skip for now"):
            if reach("Use my phone", "qr-pairing", "scan|pairing|sign in from"):
                record("QR", "REVIEW", "Actual pairing screen captured; no phone authorization attempted")
                key("BACK")
            # Open manual login without entering any account credentials.
            if contains(tree(), "Sign in with AniList"):
                mode = select("Sign in with AniList", tap_fallback=True)
                snapshot("manual-anilist", 6)
                record("Manual login launch", "PASS" if mode and alive() and foreground() else "NOT VERIFIED", (mode or "unreached") + "; no credentials used")
                if not alive():
                    return
                key("BACK")
        if contains(tree(), r"^Skip for now$"):
            reach(r"^Skip for now$", "setup-complete")
    root = dismiss_tour(wait_tree())
    if not home_visible(root):
        root = wait_tree(home_visible, attempts=3)
    if not capture_screen("home", home_visible, root):
        return
    # Check the Settings landing screen before optional detail/section walks.
    # Enter Settings with a real remote from the top bar. Do not let a touch fallback hide a broken D-pad path.
    root = wait_tree(attempts=1)
    if not contains(root, r"^Settings$"):
        record("Settings visibility", "FAIL", "Settings is absent from Home accessibility tree")
    else:
        record("Settings visibility", "PASS", "Settings is present in the Home navigation")
    mode = None
    if not re.search(r"Home", focus_label(root), re.I):
        key("DPAD_UP", .25)
    for _ in range(10):
        root = wait_tree(attempts=1)
        if re.search(r"Settings", focus_label(root), re.I):
            key("DPAD_CENTER")
            mode = "D-pad"
            break
        key("DPAD_RIGHT", .25)
    if not mode:
        mode = select(r"^Settings$", max_moves=16, tap_fallback=False)
    settings = mode and capture_screen("settings", settings_visible, wait_tree(settings_visible, attempts=2))
    if not mode:
        snapshot("blocked-before-settings", wait=0)
        record("Settings", "FAIL", "Settings target not reachable")
    if settings:
        record("Settings navigation", "OBSERVED", mode)
    if not EXTENDED:
        record("Additional tests", "NOT RUN", "This pass checks Home and Settings only")
        return
    extended_checks()

def open_route(route):
    adb("shell", "am", "start", "-W", "-n", COMPONENT, "--es",
        "io.github.anilifecommunity.anilife.extra.ROUTE", route)
    time.sleep(2)
    return dismiss_tour(wait_tree(attempts=2))

def tap_visible(root, target):
    for n in root.iter("node"):
        if not matches(n, target) or n.get("enabled") == "false":
            continue
        bounds = list(map(int, re.findall(r"\d+", n.get("bounds", ""))))
        if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
            adb("shell", "input", "tap", str((bounds[0]+bounds[2])//2), str((bounds[1]+bounds[3])//2))
            time.sleep(.7)
            return True
    return False

def find_and_open(target, scrolls=3):
    # Screen coverage may use touch; remote coverage is recorded separately.
    for i in range(scrolls + 1):
        root = wait_tree(attempts=1)
        if tap_visible(root, target):
            return True
        if i < scrolls:
            key("DPAD_DOWN", .35)
    return False

def login_probe(service):
    open_route("more")
    target = r"Continue with " + service
    if not find_and_open(target, 3):
        record(service + " login", "NOT VERIFIED", "Sign-in button not reached")
        return
    time.sleep(5)
    root = snapshot("login-" + service.lower(), wait=0)
    unavailable = contains(root, r"sign-in unavailable|missing the .*sign-in configuration")
    web = any(n.get("class") == "android.webkit.WebView" for n in root.iter("node"))
    if unavailable:
        record(service + " login", "FAIL", "Missing OAuth configuration dialog")
    elif web and alive() and foreground():
        record(service + " login", "REVIEW", "OAuth web view opened; page and keyboard need visual review; no credentials used")
    else:
        record(service + " login", "NOT VERIFIED", "OAuth web view not confirmed")
    key("BACK")

def journal_probe():
    open_route("more")
    if not find_and_open(r"Anime Journal", 8):
        snapshot("blocked-journal")
        record("Journal", "NOT VERIFIED", "Journal entry was not reached")
        return
    root = snapshot("journal")
    markers = contains(root, r"New entry") and contains(root, r"Journal library")
    nav_overlap = contains(root, r"^Schedule$") and contains(root, r"^Downloads$")
    record("Journal modal", "PASS" if markers and not nav_overlap else "FAIL",
           "Shared Journal library and New entry checked; parent navigation must not be exposed")
    if markers and tap_visible(root, r"^New entry$"):
        editor = snapshot("journal-editor")
        record("Journal editor", "PASS" if contains(editor, r"Anime title") and contains(editor, r"Your thoughts") else "FAIL",
               "Shared journal editor fields checked without creating account data")
        key("BACK")
    key("BACK")

def theme_probe():
    for theme in ("Light", "Dark", "AMOLED black"):
        open_route("home")
        open_route("settings")
        if not find_and_open(r"^Appearance(?:\s|$)", 2):
            record("Theme " + theme, "NOT VERIFIED", "Appearance not reached")
            continue
        if not find_and_open(r"^Background(?:\s|$)(?! image)", 5):
            record("Theme " + theme, "NOT VERIFIED", "Background picker not reached")
            continue
        picker = wait_tree(attempts=2)
        if not tap_visible(picker, r"^" + re.escape(theme) + r"(?:\s|$)"):
            record("Theme " + theme, "NOT VERIFIED", "Requested theme not visible")
            continue
        key("BACK")
        settings = snapshot("theme-setting-" + theme.lower().replace(" ", "-"), wait=0)
        confirmed = contains(settings, re.escape(theme))
        open_route("home")
        home = snapshot("home-" + theme.lower().replace(" ", "-"))
        record("Home " + theme, "REVIEW" if confirmed and home_visible(home) else "NOT VERIFIED",
               "Check title, top navigation and backdrop visually; setting and Home markers checked")

def parity_settings_probe():
    open_route("settings")
    if find_and_open(r"^Player(?:\s|$)", 4):
        for title in ("Afterglow", "Ambient video glow"):
            found = False
            for _ in range(8):
                if contains(wait_tree(attempts=1), re.escape(title)):
                    found = True
                    break
                key("DPAD_DOWN", .25)
            record(title + " setting", "PASS" if found else "NOT VERIFIED", "Presence of the setting; actual playback effect requires visual testing")
        snapshot("player-parity-settings", wait=0)
    open_route("settings")
    if find_and_open(r"^Accounts & sync(?:\s|$)", 4):
        for title in ("Discord", "Simkl"):
            found = False
            for _ in range(10):
                if contains(wait_tree(attempts=1), re.escape(title)):
                    found = True
                    break
                key("DPAD_DOWN", .25)
            record(title + " entry point", "REVIEW" if found else "NOT VERIFIED", "Account setting only; no account authentication attempted")
        snapshot("account-parity-settings", wait=0)

def extended_checks():
    login_probe("AniList")
    login_probe("MyAnimeList")
    journal_probe()
    theme_probe()
    parity_settings_probe()
    root = open_route("home")
    before = focus_label(root)
    key("DPAD_DOWN", .8)
    after = snapshot("home-dpad-down")
    label_after = focus_label(after)
    record("Remote down", "PASS" if label_after and before != label_after else "NOT VERIFIED",
           "Focus before: " + before + "; after: " + label_after)
    record("QR pairing / Discord / Simkl / account sync", "NOT RUN", "Requires a separate device or authorized account; no credentials used")

try:
    main()
except Exception as exc:
    record("Probe interruption", "ERROR", str(exc))
    try:
        snapshot("interrupted")
    except Exception:
        pass
finally:
    record("Final process", "PASS" if alive() else "FAIL", "pidof")
    report = "# TV UI smoke evidence\n\nScreenshots are actual emulator frames; REVIEW/OBSERVED/NOT VERIFIED are not passing assertions.\n\n| Check | Result | Detail |\n|---|---|---|\n"
    report += "".join("| %s | %s | %s |\n" % row for row in rows)
    (OUT / "report.md").write_text(report, encoding="utf-8")
    if any(status in {"FAIL", "ERROR"} for _, status, _ in rows):
        raise SystemExit(1)
