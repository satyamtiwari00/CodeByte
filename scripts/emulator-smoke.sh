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
    if grep -Fiq "$label" ui.xml; then return; fi
    sleep 2
  done
  cat ui.xml
  return 1
}

tap_label() {
  python3 - "$1" <<'PYTHON'
import re
import subprocess
import sys
from xml.etree import ElementTree

tree = ElementTree.parse("ui.xml")
node = next(item for item in tree.iter("node") if item.get("text", "").casefold() == sys.argv[1].casefold())
left, top, right, bottom = map(int, re.findall(r"\d+", node.attrib["bounds"]))
subprocess.run(["adb", "shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2)], check=True)
PYTHON
}

dump_ui 'content-desc="CodeByte"'
adb shell pidof com.pocketagent.app
grep -Fq 'Projects' ui.xml
tap_label 'Tools'
dump_ui 'text="Integrations"'
dump_ui 'Parallel specialists · 0'
tap_label 'Parallel specialists · 0'
dump_ui 'text="10"'
tap_label '10'
dump_ui 'Parallel specialists · 10'
grep -Fq 'Add MCP or REST connector' ui.xml
tap_label 'Browse connector catalog'
dump_ui 'text="Connector catalog"'
grep -Fq 'Search the public MCP Registry' ui.xml
grep -Fq 'GitHub MCP' ui.xml
adb shell input keyevent 4

dump_ui 'text="Integrations"'
tap_label 'Skills library'
dump_ui 'text="Review a code change"'
tap_label 'Review a code change'
dump_ui 'text="Enable for chat"'
tap_label 'Enable for chat'
dump_ui 'Review a code change · enabled'
adb shell input keyevent 4

dump_ui 'text="Integrations"'
tap_label 'Settings'
dump_ui 'text="Model providers"'
tap_label 'Light'
dump_ui 'content-desc="Light theme selected"'
tap_label 'Dark'
dump_ui 'content-desc="Dark theme selected"'
tap_label 'System'
dump_ui 'content-desc="System theme selected"'
tap_label 'Browse provider presets'
dump_ui 'text="Provider presets"'
grep -Fq 'OpenRouter Free Models Router' ui.xml
grep -Fq 'DeepSeek' ui.xml
tap_label 'Search providers'
adb shell input text Kimi
dump_ui 'text="Kimi (Moonshot)"'
tap_label 'Kimi (Moonshot)'
dump_ui 'text="Provider profile"'
grep -Fq 'Save and use' ui.xml
