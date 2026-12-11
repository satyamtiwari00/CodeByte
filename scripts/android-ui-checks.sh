#!/usr/bin/env bash
set -euo pipefail
adb install -r dist-tests/app-debug-androidTest.apk
# Raw mode prints the terminal instrumentation code in addition to the result bundle.
adb shell am instrument -w -r com.pocketagent.app.test/com.pocketagent.app.CodeByteUiChecks | tee codebyte-ui-checks.txt
grep -Eq '^INSTRUMENTATION_RESULT: stream=CodeByte UI checks passed[[:space:]]* codebyte-ui-checks.txt
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]* codebyte-ui-checks.txt
 codebyte-ui-checks.txt
grep -Fq 'INSTRUMENTATION_CODE: -1' codebyte-ui-checks.txt
 codebyte-ui-checks.txt
 codebyte-ui-checks.txt
grep -Fq 'INSTRUMENTATION_CODE: -1' codebyte-ui-checks.txt
