# CodeByte Changelog

These entries track published Android previews. The [GitHub Releases page](https://github.com/satyamtiwari00/CodeByte/releases) includes the APK and checksum for each tag.

## v0.6.1-preview-70cf4c1

**Published 9 December 2026 · Android preview · 93.2 KiB APK**

- The Android launcher and app header use the supplied mint-green CodeByte mark. The repository also displays the original artwork.
- The APK includes the adaptive launcher icon. Android emulator screenshots confirmed that the header displays the logo in both Light and Dark mode. See the [release build](https://github.com/satyamtiwari00/CodeByte/actions/runs/48325579482).

[Download APK](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.6.1-preview-70cf4c1/CodeByte-v0.6.1-preview.apk) · [SHA-256 checksum](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.6.1-preview-70cf4c1/SHA256SUMS.txt)

## v0.6.0-preview-50fe194

**Published 9 December 2026 · Android preview · 90.0 KiB APK**

### Added

- Native Android System, Light and Dark appearance modes with Astryx-inspired semantic colors.
- Full-screen Settings, searchable provider presets, and a dedicated provider setup screen.
- Up to ten parallel specialists and a coordinator. Presets and installed plugin workflows can configure the worker count, tool budget, and session guidance.
- Installable editor profiles for font size, line wrapping, and syntax highlighting.
- OpenCode Console Chat and Responses presets, a Kimi/Moonshot preset, and an OpenAI Responses adapter.

### Verified

Seventeen automated tests passed. The Android API 35 emulator exercised appearance switching, the provider setup flow, skill activation, connector browsing, and selecting ten specialists. Ten concurrent HTTPS requests completed against a local model fixture. The APK passed signature and size checks in the [release build](https://github.com/satyamtiwari00/CodeByte/actions/runs/48256070622).

The APK is a debug-signed preview. Commercial provider credentials and physical Android devices still need verification. Plugin packs configure declared capabilities. Storage and sandbox implementation live in the Android app.

[Download APK](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.6.0-preview-50fe194/CodeByte-v0.6.0-preview.apk) · [SHA-256 checksum](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.6.0-preview-50fe194/SHA256SUMS.txt) · [Plugin guide](https://github.com/satyamtiwari00/CodeByte/blob/v0.6.0-preview-50fe194/docs/plugins.md)

## v0.5.0-preview-3563fa5

**Published 9 December 2026 · Android preview · 82.0 KiB APK**

CodeByte adds a versioned plugin harness for model providers, connectors, skills, and agent roles.

### Added

- Saved model profiles with separate encrypted keys and provider presets for OpenRouter, OpenRouter Free Models Router, NVIDIA NIM, OpenAI, Anthropic, DeepSeek, and Gemini.
- A custom HTTPS JSON adapter with a request template, response pointer, and API-key header.
- A package installer for version 2 JSON manifests and a Skills library that accepts standalone `SKILL.md` instructions. Version 1 manifests still load.
- Public MCP Registry search and MCP tools, prompts, and resources. Up to four MCP servers can contribute tools to an agent session.
- A review prompt and workspace index resource in the companion MCP server.

### Verified

Thirteen automated tests passed. The Android API 35 emulator verified the connector catalog, skill activation, and provider presets. The APK passed the signature and size checks. See the [release build](https://github.com/satyamtiwari00/CodeByte/actions/runs/48252662665).

This is a debug-signed preview. Physical devices and live provider credentials still need verification. Plugin manifests add declarative capabilities and guidance. External code can be hosted behind a separate MCP server.

[Download APK](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.5.0-preview-3563fa5/CodeByte-v0.5.0-preview.apk) · [SHA-256 checksum](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.5.0-preview-3563fa5/SHA256SUMS.txt) · [Plugin author guide](https://github.com/satyamtiwari00/CodeByte/blob/v0.5.0-preview-3563fa5/docs/plugins.md)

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

The versions above have published GitHub preview tags.
