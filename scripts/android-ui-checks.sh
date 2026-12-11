#!/usr/bin/env bash
set -euo pipefail
adb install -r dist-tests/app-debug-androidTest.apk
adb shell am instrument -w com.pocketagent.app.test/com.pocketagent.app.CodeByteUiChecks | tee codebyte-ui-checks.txt
grep -Fq 'CodeByte UI checks passed' codebyte-ui-checks.txt
grep -Fq 'INSTRUMENTATION_CODE: -1' codebyte-ui-checks.txt
