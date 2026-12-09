# CodeByte Changelog

These entries track published Android previews. The [GitHub Releases page](https://github.com/satyamtiwari00/CodeByte/releases) includes the APK and checksum for each tag.

## v0.4.0-preview-93d2c82

**Published 9 December 2026 · Android preview · 61.7 KiB APK**

This preview adds MCP and parallel agents to CodeByte’s Android coding workspace.

### Added

- An HTTPS Streamable HTTP MCP client with tool discovery, schema browsing, and per-call approval in Agent mode.
- A companion read-only workspace MCP server with stdio and Streamable HTTP modes.
- Custom HTTPS GET and JSON POST connectors, plus a GitHub repository API preset.
- JSON plugin manifests for coordinator guidance and specialist roles.
- Up to three parallel read-only specialists and a coordinator that proposes changes.
- Native Anthropic Messages and Gemini generateContent adapters alongside OpenAI-compatible Chat Completions.

### Verified

The APK build, unit tests, signature check, Android API 35 emulator launch, and Integrations UI check passed in [GitHub Actions](https://github.com/satyamtiwari00/CodeByte/actions/runs/48241596352). The downloaded APK matched its published SHA-256 checksum. This is a debug-signed preview. Physical devices and live provider accounts still need verification.

[Download APK](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.4.0-preview-93d2c82/CodeByte-v0.4.0-preview.apk) · [SHA-256 checksum](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.4.0-preview-93d2c82/SHA256SUMS.txt) · [Source at this tag](https://github.com/satyamtiwari00/CodeByte/tree/v0.4.0-preview-93d2c82)

## v0.1-preview

**Published 8 December 2026 · Android preview · 25.7 KiB APK**

The first public preview shipped under the name **Pocket Agent**. It introduced the native dark Android workspace, Agent, Plan and Ask modes, file editing with approval, and configurable compatible model settings.

This version is preserved as a debug-signed historical preview. For the newer APK, see the [CodeByte v0.4.0 preview](https://github.com/satyamtiwari00/CodeByte/releases/tag/v0.4.0-preview-93d2c82).

[Download APK](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.1-preview/PocketAgent-v0.1-preview.apk) · [SHA-256 checksum](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.1-preview/SHA256SUMS.txt) · [Source at this tag](https://github.com/satyamtiwari00/CodeByte/tree/v0.1-preview)

## Development between releases

- **v0.2 development work** improved the Android UI and added persistent history, cancellation, workspace search, ZIP export, and file backups.
- **v0.3 development work** added isolated projects, per-project histories, syntax highlighting, and bounded read-only workspace tools.

GitHub’s published release history contains the two preview tags listed above.
