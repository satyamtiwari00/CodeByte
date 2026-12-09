#!/usr/bin/env bash
set -euo pipefail

adb install dist/app-debug.apk
adb shell wm size 1080x2400
adb shell wm density 420
adb shell input keyevent 224
adb shell wm dismiss-keyguard
adb shell am start -W -n com.pocketagent.app/.MainActivity

dump_ui() {
  local label="$1"
  local attempt
  for attempt in 1 2 3 4 5; do
    adb shell uiautomator dump /sdcard/codebyte-ui.xml >/dev/null
    adb pull /sdcard/codebyte-ui.xml ui.xml >/dev/null
    if grep -Fq "$label" ui.xml; then return; fi
    sleep 2
  done
  cat ui.xml
  return 1
}

dump_ui 'content-desc="CodeByte"'
adb shell pidof com.pocketagent.app
grep -Fq 'Projects' ui.xml
grep -Fq 'Settings' ui.xml
python3 - <<'PY'
import re
import subprocess
from xml.etree import ElementTree

tree = ElementTree.parse("ui.xml")
tools = next(node for node in tree.iter("node") if node.get("text") == "Tools")
left, top, right, bottom = map(int, re.findall(r"\d+", tools.attrib["bounds"]))
subprocess.run(["adb", "shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2)], check=True)
PY
dump_ui 'text="Integrations"'
grep -Fq 'Run parallel agents' ui.xml
grep -Fq 'Add MCP or REST connector' ui.xml
grep -Fq 'Add plugin manifest' ui.xml
