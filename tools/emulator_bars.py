"""Sync or restore bar insets on the Android 11 atlashu AVD. Restarts Android."""
import argparse
import hashlib
import re
import shlex
import struct
import subprocess

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("serial")
parser.add_argument("mode", choices=["sync", "restore"])
args = parser.parse_args()
adb = ["adb", "-s", args.serial]


def shell(*command):
    return subprocess.check_output(adb + ["shell", *command], text=True).strip()


if not args.serial.startswith("emulator-") or shell("getprop ro.kernel.qemu") != "1":
    raise SystemExit("Emulator required")
if subprocess.check_output(adb + ["emu", "avd", "name"], text=True).splitlines()[0] != "atlashu":
    raise SystemExit("Expected atlashu")

path = "/data/resource-cache/product@overlay@NavigationBarMode3Button@NavigationBarMode3ButtonOverlay.apk@idmap"
service = "com.ecarx.systemui.plugin/.EmulatorBarsService"
services = shell("settings get secure enabled_accessibility_services").split(":")
data = subprocess.check_output(adb + ["exec-out", "su", "0", "cat", path])
# This exact image has one mapping for config_navBarInteractionMode. Two inline
# dimension entries precede it in ascending resource ID order when synced.
count = 0x21f
entries = 0x22f
stock = data[:count] + b"\x01" + data[count+1:entries] + data[-9:]
if hashlib.sha256(stock).hexdigest() != "e9f782789b0ca25143c08a1afb2ea9f58ef6bb9df4cf2f19e802073e936e1e0a":
    raise SystemExit("Unsupported three-button overlay")


def dimensions(top, bottom):
    return (stock[:count] + b"\x03" + stock[count+1:entries]
            + struct.pack("<IBI", 0x010501ae, 5, bottom * 256 + 1)
            + struct.pack("<IBI", 0x0105024a, 5, top * 256 + 1) + stock[entries:])


if data != stock and (len(data) != len(stock) + 18 or data != dimensions(data[entries+15], data[entries+6])):
    raise SystemExit("Unexpected overlay changes")
target = stock
if args.mode == "sync":
    if service not in services:
        raise SystemExit("Enable Atlas emulator accessibility service first")
    config = shell("content call --uri content://com.geely.atlaslauncher.theme/bars --method getBarsConfig")
    heights = dict(re.findall(r"sysui_bar_(top|bottom)_height_dp=(\d+)", config))
    top, bottom = int(heights["top"]), int(heights["bottom"])
    if not (48 <= top <= 128 and 72 <= bottom <= 152):
        raise SystemExit("Unsupported heights")
    target = dimensions(top, bottom)
    print(f"Top {top} dp, bottom {bottom} dp", flush=True)
elif service in services:
    services.remove(service)
    shell("settings put secure enabled_accessibility_services " + shlex.quote(":".join(services)))
if data != target:
    # Stage beside the current file so the replacement is atomic.
    shell(f"su 0 sh -c 'set -e; cp -p {path} {path}.atlas; "
          f"echo {target.hex()} | xxd -r -p > {path}.atlas; "
          f"test $(wc -c < {path}.atlas) -eq {len(target)}; "
          f"restorecon {path}.atlas; mv {path}.atlas {path}; stop; start'")
