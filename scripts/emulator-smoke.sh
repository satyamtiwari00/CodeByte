#!/usr/bin/env bash
set -Eeuo pipefail
trap 'printf "Android smoke check failed at line %s: %s\n" "$LINENO" "$BASH_COMMAND" >&2' ERR

adb install dist/app-debug.apk
# Seed the exact legacy on-disk format before the upgraded app first opens.
adb shell run-as com.pocketagent.app mkdir -p shared_prefs
cat <<'XML' | adb shell -T run-as com.pocketagent.app tee shared_prefs/MainActivity.xml >/dev/null
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><string name="history">[{"role":"user","content":"Legacy migration marker"}]</string></map>
XML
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
  echo "Missing from emulator UI: $label" >&2
  cat ui.xml
  return 1
}

hide_ime() {
  local state
  state=$(adb shell dumpsys input_method)
  if grep -Eq 'mInputShown=true|mIsInputViewShown=true' <<< "$state"; then
    adb shell input keyevent KEYCODE_BACK
  fi
}

tap_label() {
  python3 - "$1" <<'PYTHON'
import re
import subprocess
import sys
from xml.etree import ElementTree

tree = ElementTree.parse("ui.xml")
node = next(item for item in tree.iter("node") if item.get("text", "").casefold() == sys.argv[1].casefold() or item.get("content-desc", "").casefold() == sys.argv[1].casefold())
left, top, right, bottom = map(int, re.findall(r"\d+", node.attrib["bounds"]))
subprocess.run(["adb", "shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2)], check=True)
PYTHON
}

type_slash() {
  local command="$1" index
  # A separate ADB command per character avoids reordered key events on busy emulators.
  for ((index=0; index<${#command}; index++)); do
    adb shell input text "${command:index:1}"
    sleep 0.08
  done
}

brand_check=$(mktemp -d)
trap 'rm -rf "$brand_check"' EXIT
cat > "$brand_check/CheckBrand.java" <<'JAVA'
import java.io.File;
import javax.imageio.ImageIO;

class CheckBrand {
    public static void main(String[] args) throws Exception {
        var screenshot = ImageIO.read(new File(args[0]));
        int mintPixels = 0;
        for (int y = 0; y < screenshot.getHeight() / 8; y++) {
            for (int x = 0; x < screenshot.getWidth() / 4; x++) {
                int pixel = screenshot.getRGB(x, y);
                int red = (pixel >> 16) & 255;
                int green = (pixel >> 8) & 255;
                int blue = pixel & 255;
                if (Math.abs(red - 106) <= 4 && Math.abs(green - 245) <= 4 && Math.abs(blue - 185) <= 4) {
                    mintPixels++;
                }
            }
        }
        if (mintPixels < 250) throw new AssertionError("CodeByte logo was not visible in the app header");
        System.out.println("CodeByte brand verified in " + args[1] + " theme");
    }
}
JAVA

check_brand() {
  adb exec-out screencap -p > "$brand_check/header.png"
  java "$brand_check/CheckBrand.java" "$brand_check/header.png" "$1"
}

dump_ui 'content-desc="CodeByte"'
adb shell pidof com.pocketagent.app
grep -Fq 'Projects' ui.xml
grep -Fq 'Choose model' ui.xml
tap_label 'Chat message'
type_slash '/mode'
hide_ime
dump_ui 'content-desc="/mode Choose Agent, Plan or Ask"'
tap_label '/mode Choose Agent, Plan or Ask'
dump_ui 'text="Choose mode"'
tap_label 'Plan'
dump_ui 'text="Plan ▾"'
dump_ui 'Legacy migration marker'
tap_label 'Chat message'
type_slash '/new'
hide_ime
dump_ui 'content-desc="/new Start a new chat"'
tap_label '/new Start a new chat'
dump_ui 'text="New chat"'
if grep -Fq 'Legacy migration marker' ui.xml; then exit 1; fi
tap_label 'Chat message'
adb shell input text 'DraftPersistenceMarker'
dump_ui 'DraftPersistenceMarker'
adb shell input keyevent 3
draft_saved() {
  adb shell run-as com.pocketagent.app cat files/chat-sessions/default.json | grep -Fq '"draft":"DraftPersistenceMarker"'
}
# HOME schedules onPause asynchronously; wait for its disk write before simulating process death.
for attempt in 1 2 3 4 5 6; do
  if draft_saved; then break; fi
  sleep 1
done
draft_saved
adb shell am force-stop com.pocketagent.app
adb shell am start -W -n com.pocketagent.app/.MainActivity
dump_ui 'DraftPersistenceMarker'
tap_label 'Chats'
dump_ui 'Previous chat'
tap_label 'Previous chat'
dump_ui 'text="Open"'
tap_label 'Open'
dump_ui 'Legacy migration marker'
tap_label 'Chat message'
type_slash '/fork'
hide_ime
dump_ui 'content-desc="/fork Fork this chat"'
tap_label '/fork Fork this chat'
dump_ui 'Fork of Previous chat'
dump_ui 'Legacy migration marker'
adb shell am force-stop com.pocketagent.app
adb shell am start -W -n com.pocketagent.app/.MainActivity
dump_ui 'Fork of Previous chat'
dump_ui 'Legacy migration marker'
tap_label 'Chats'
dump_ui 'text="Previous chat"'
tap_label 'Previous chat'
dump_ui 'text="Open"'
tap_label 'Open'
dump_ui 'Legacy migration marker'
tap_label 'Chats'
dump_ui 'Previous chat  ✓'
tap_label 'Previous chat  ✓'
dump_ui 'text="Fork before a message"'
tap_label 'Fork before a message'
dump_ui 'text="1. You: Legacy migration marker"'
tap_label '1. You: Legacy migration marker'
dump_ui 'text="Fork chat?"'
tap_label 'Fork'
dump_ui 'Fork of Previous chat'
if grep -Fq 'Legacy migration marker' ui.xml; then
  echo 'Selected message should not be copied into the fork' >&2
  exit 1
fi
tap_label 'Chats'
dump_ui 'text="Previous chat"'
tap_label 'Previous chat'
dump_ui 'text="Open"'
tap_label 'Open'
dump_ui 'Legacy migration marker'
tap_label 'Chat message'
type_slash '/help'
hide_ime
dump_ui 'content-desc="/help List chat commands"'
tap_label '/help List chat commands'
dump_ui 'text="Chat commands"'
tap_label 'Close'
dump_ui 'content-desc="Chat message"'
tap_label 'Chat message'
type_slash '/skills'
hide_ime
dump_ui 'content-desc="/skills Open the skills library"'
tap_label '/skills Open the skills library'
dump_ui 'text="Skills library"'
tap_label 'Close'
# The previous command dismissed the IME. Back here would exit the app.
dump_ui 'content-desc="Open navigation"'
tap_label 'Open navigation'
dump_ui 'text="Chat"'
grep -Fq 'text="Files"' ui.xml
grep -Fq 'text="Settings"' ui.xml
# Exercise the root instructions editor with app-private workspace data.
adb shell run-as com.pocketagent.app mkdir -p files/workspace
printf 'ProjectGuidanceSmokeMarker' | adb shell -T run-as com.pocketagent.app tee files/workspace/AGENTS.md >/dev/null
dump_ui 'text="Files"'
tap_label 'Files'
dump_ui 'text="Project instructions"'
tap_label 'Project instructions'
dump_ui 'text="Edit AGENTS.md"'
grep -Fiq 'Edit SKILL.md' ui.xml
tap_label 'Edit AGENTS.md'
dump_ui 'ProjectGuidanceSmokeMarker'
tap_label '‹  Back to files'
dump_ui 'content-desc="Open navigation"'
tap_label 'Open navigation'
dump_ui 'text="Tools"'
tap_label 'Tools'
dump_ui 'text="Integrations"'
tap_label 'CodeByte on GitHub'
dump_ui 'text="Connect GitHub read only"'
dump_ui 'Import public CodeByte source'
tap_label 'Connect GitHub read only'
dump_ui 'Fine-grained GitHub token'
dump_ui 'Save and enable'
tap_label 'Cancel'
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
tap_label 'Open navigation'
dump_ui 'text="Settings"'
tap_label 'Settings'
dump_ui 'text="Model providers"'
tap_label 'Light'
dump_ui 'content-desc="Light theme selected"'
check_brand Light
tap_label 'Dark'
dump_ui 'content-desc="Dark theme selected"'
check_brand Dark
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
grep -Fq 'Browse available models' ui.xml
