# CodeByte

A lightweight native Android coding workspace inspired by modern AI coding assistants. Bring your own compatible model API; no Termux or desktop installation is required.

[**Download Android Preview (APK)**](https://github.com/satyamtiwari00/PocketAgent/releases/download/v0.1-preview/PocketAgent-v0.1-preview.apk) · [Release notes and checksum](https://github.com/satyamtiwari00/PocketAgent/releases/tag/v0.1-preview)

**Status:** Early development preview; physical-device testing is pending.

## v0.3 development work (formerly PocketAgent)

CodeByte adds separate local projects and per-project history, lightweight syntax highlighting, project instructions via `SKILL.md`, and a bounded agent loop with read-only file listing, reading and search. AI file writes still require explicit approval. The CI pipeline publishes versioned preview APKs only after signature, size and emulator launch/UI checks pass. Full terminal execution, MCP, Git synchronization, multi-agent orchestration and permanent signing are future work.

[All CodeByte releases](https://github.com/satyamtiwari00/PocketAgent/releases)

## v0.2 development work

The Android UI adapts the [Astryx Neutral](https://github.com/meta/astryx/tree/main/packages/themes/neutral) semantic color tokens and component conventions. Astryx does not yet ship Android bindings, so this is a native adaptation, not the official React package. See [third-party notices](THIRD_PARTY_NOTICES.md).

Added persistent conversation history (last 60 messages, stored in app-private storage), request cancellation, workspace search, ZIP export, current/proposed file review, backups before agent edits, and atomic file writes. The CI checks APK signing and a 50 MiB size ceiling, then runs an Android API 35 emulator installation/launch smoke test. The new version is not a stable production release until it is tested.

## Current capabilities

- Agent, Plan and Ask modes
- Local project file explorer and code editing
- AI-proposed file changes with explicit approval
- Configurable HTTPS API endpoint and model ID
- Android Keystore encrypted API key storage
- Static HTML preview (scripts and network access disabled)

## Install a development build

Open [GitHub Actions](https://github.com/satyamtiwari00/PocketAgent/actions), choose a successful **Build Android APK** run and download its PocketAgent-debug artifact. Extract the APK and install it on a compatible Android device. Debug builds are for testing; device compatibility and API connectivity still require verification.

## Build

Requires JDK 17, Gradle 8.9 and Android SDK 35. Run `gradle :app:assembleDebug`. The repository includes a GitHub Actions build workflow.

## Privacy and limitations

Your configured AI provider receives prompts and selected workspace excerpts after approval. Do not include credentials or confidential files in prompts or project files. Use only providers you are eligible to use. No API key is bundled. This is an early MVP, not a complete Claude Code or Codex replacement. Terminal execution, MCP and autonomous multi-step coding are not implemented.

CodeByte is independent and is not affiliated with Anthropic or OpenAI.
