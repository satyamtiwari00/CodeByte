# CodeByte

<img src="docs/assets/codebyte-logo.webp" width="144" height="144" alt="CodeByte logo">

**An Android coding workspace with AI agents, local projects, and support for your own model API.**

[![Android preview build](https://github.com/satyamtiwari00/CodeByte/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/satyamtiwari00/CodeByte/actions/workflows/build.yml)

[Download Android preview](https://github.com/satyamtiwari00/CodeByte/releases) · [Changelog](CHANGELOG.md) · [Feature audit](docs/compatibility.md) · [185-point backlog](docs/opencode-185.md) · [Report an issue](https://github.com/satyamtiwari00/CodeByte/issues/new)

## Install

On the [Releases page](https://github.com/satyamtiwari00/CodeByte/releases), open the newest tested Android preview and download its APK and matching `SHA256SUMS.txt` under Assets. Android 8.0 (API 26) or newer is required. These APKs are debug-signed. To preserve private app data, install an update only if Android accepts it over the installed version. Do not uninstall or clear data to work around a signing mismatch. Project ZIPs do not include private chat history or credentials.

### Saved chats (v0.10.0 preview)

Open **Chats** or type `/sessions`. Search by title or message text, then select a chat to open, rename, archive, or permanently delete it after confirmation. Use **New chat** or `/new` to start a separate conversation. An existing project's legacy history appears as **Previous chat**. Drafts save when leaving a chat or when Android pauses the app. Attachments are not persisted as drafts. Older messages already removed by previous versions cannot be recovered.

### Release history

| Published | Preview | What shipped | APK |
| --- | --- | --- | --- |
| 9 Dec 2026 | [v0.6.1](https://github.com/satyamtiwari00/CodeByte/releases/tag/v0.6.1-preview-70cf4c1) | Mint-green CodeByte logo in the Android launcher and app header | [93.2 KiB](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.6.1-preview-70cf4c1/CodeByte-v0.6.1-preview.apk) |
| 9 Dec 2026 | [v0.6.0](https://github.com/satyamtiwari00/CodeByte/releases/tag/v0.6.0-preview-50fe194) | Light and Dark themes, full-screen Settings, ten-agent workflows, editor profiles, OpenCode and Kimi | [90.0 KiB](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.6.0-preview-50fe194/CodeByte-v0.6.0-preview.apk) |
| 9 Dec 2026 | [v0.5.0](https://github.com/satyamtiwari00/CodeByte/releases/tag/v0.5.0-preview-3563fa5) | Provider and connector plugin packages, custom JSON APIs, reusable skills, and MCP Registry browsing | [82.0 KiB](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.5.0-preview-3563fa5/CodeByte-v0.5.0-preview.apk) |
| 9 Dec 2026 | [v0.4.0](https://github.com/satyamtiwari00/CodeByte/releases/tag/v0.4.0-preview-93d2c82) | MCP client and companion server, REST connectors, JSON plugins, parallel agents, Anthropic and Gemini adapters | [61.7 KiB](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.4.0-preview-93d2c82/CodeByte-v0.4.0-preview.apk) |
| 8 Dec 2026 | [v0.1](https://github.com/satyamtiwari00/CodeByte/releases/tag/v0.1-preview) | First public preview, originally called Pocket Agent, with Agent, Plan, and Ask modes and reviewable file edits | [25.7 KiB](https://github.com/satyamtiwari00/CodeByte/releases/download/v0.1-preview/PocketAgent-v0.1-preview.apk) |

## What CodeByte can do

| Feature | How it works |
| --- | --- |
| Local projects | Import, edit, and search files. Keep separate local conversations per project and export the workspace as ZIP. |
| AI-assisted changes | Use Agent, Plan, or Ask. Review a compact line diff or switch to the full before/after text before applying a replacement. |
| Parallel agents | Run up to ten read-only specialists, then let the coordinator combine their findings. |
| Connectors and plugins | Browse MCP tools, make HTTPS REST requests, and add specialist roles through JSON manifests. |
| Model providers | Configure an OpenAI-compatible, Anthropic Messages, or Gemini endpoint with your own model ID and credentials. |

## Plugin harness

Version 2 packages can register model provider presets, REST or MCP connector presets, skills, agent roles, workflows, and editor profiles without an APK rebuild. See the [plugin author guide](docs/plugins.md) for the manifest format and a custom API example.

- **Settings → Browse provider presets** includes OpenRouter, its Free Models Router, NVIDIA NIM, OpenAI, Anthropic, DeepSeek, Gemini, OpenCode Console, and Kimi. Save multiple profiles with separate keys. A custom JSON adapter maps HTTPS request and response fields for additional APIs.
- **Tools → Browse connector catalog** searches the public MCP Registry. Browse a saved server's tools, prompts, and resources, or enable up to four MCP servers for chat.
- **Tools → Skills library** imports Markdown skills and controls which instructions a chat receives. The Android file picker accepts plugin JSON and `SKILL.md`.

## Mobile appearance

Open **Settings → Appearance** to choose System, Light, or Dark. CodeByte adapts Astryx semantic design tokens to the native Android views. Provider browsing and setup use full-screen views.

### Incremental replies

When you turn on streaming for an OpenAI-compatible, Anthropic Messages, or OpenAI Responses profile, chat shows a live preview of the model's structured final summary. Tool arguments and proposed edits remain outside the live preview. If the provider returns plain text, a non-streamed response, or a final response with another field before the summary, chat waits for the full reply. Stopped or failed requests do not save partial answers.

## Quick start

1. Open **Settings** and select an API format. Enter a base URL, model ID, and API key if your provider requires one.
2. Open **Projects** to create or switch local workspaces. Under **Files**, import, edit, or search project files, or export a workspace ZIP.
3. Use **Agent** for proposed changes, **Plan** to discuss an implementation, and **Ask** to inspect or explain a project. Review proposed file changes before applying them.
4. Open **Tools** to add connectors, enable a plugin, or run parallel agents. The model receives data from the approved session. The app stores model and connector credentials in app-private storage encrypted with Android Keystore.

### Project instructions

Open **Files → Project instructions → Edit AGENTS.md** to add conventions for the active workspace.
CodeByte sends up to 4,000 characters from each of the workspace-root `AGENTS.md` and legacy `SKILL.md` files to the selected model as project context. Any parallel coding specialists in the same session also receive that guidance through the selected model provider. Root `AGENTS.md` takes precedence over conflicting conventions in `SKILL.md`, subject to the user's request and app rules. Nested guides do not have automatic per-folder precedence. Don't put API keys or other private data in these files. Guidance cannot approve connectors, bypass file review, or grant permissions.

### Slash commands

In chat, type `/` to open a searchable command menu. Use `/models`, `/mode`, `/agent`, `/plan`, `/ask`, `/files`, `/tools`, `/settings`, `/projects`, `/attach`, `/sessions`, `/new`, `/fork`, `/skills`, `/help`, or `/codebyte`. `/new` starts a separate chat without clearing the current one. `/fork` starts a new local chat with a copy of the current transcript. To fork an older chat, open **Chats**, choose the source, then **Fork chat**. Choose **Fork before a message** to keep only the earlier messages. The selected message and anything after it stay in the original. Drafts and attachments are not copied; project files and settings are shared with the source project. These are the commands currently implemented; OpenCode command compatibility is not complete.

### Choose models

Use **Choose model** or `/models` in a chat to pin a saved provider profile to that chat, or return to **Use app default**. A new chat starts with the app default; a fork keeps the source chat’s selection. If a pinned profile is removed, CodeByte does not send that chat to another provider until you choose one. Manage the app default under Settings.

In Settings, choose a provider preset (such as OpenRouter or NVIDIA NIM), enter your API key, then tap **Browse available models** to search models returned by that provider. Select one and tap **Save and use**. Use **Choose model** on the chat screen to switch among saved profiles. Add another profile to keep a different model ready.

For FreeLLMAPI or another compatible service, choose **Add custom provider**, select OpenAI-compatible, and enter that service's HTTPS API base URL and any required key. Model discovery uses the provider's `/models` endpoint; if it does not expose a compatible catalog, enter a model ID manually. Model access, modality, free tiers, and pricing depend on the service and account.

### Model APIs

| Format | Example base URL | Authentication | Streaming |
| --- | --- | --- | --- |
| OpenAI Responses | `https://api.openai.com/v1` | Bearer API key | Available |
| OpenAI-compatible Chat Completions | `https://integrate.api.nvidia.com/v1` | Bearer API key, when required | Available |
| Anthropic Messages | `https://api.anthropic.com/v1` | API key via `x-api-key` | Available |
| Gemini generateContent | `https://generativelanguage.googleapis.com/v1beta` | API key via `x-goog-api-key` | JSON response |

Enter a model ID available to your API account. Compatible gateways must support text chat with the adapter’s request shape. Provider account access, credits, and model availability come from the provider.

### Connectors and MCP

- **MCP over Streamable HTTP.** Add the server’s HTTPS endpoint and, when needed, its bearer token or API-key header. Browse its tools, inspect input schemas, and send JSON arguments from Tools. Enable up to four MCP servers to expose their catalogs in an Agent session. CodeByte displays the destination and arguments for approval before each proposed tool call.
- **CodeByte on GitHub.** Add a repository-scoped read-only connector, import the public source snapshot, and draft changes with your configured model. See the [Android setup guide](docs/codebyte-github.md).
- **REST.** Save an HTTPS endpoint with optional bearer authentication and send GET or JSON POST requests. The GitHub preset starts with the GitHub repository API. Inspect a connector result before attaching it to your next conversation.
- **Companion MCP server.** The Python server exposes a read-only workspace listing, file reader, review prompt, and file index resource. It supports stdio for desktop MCP clients and loopback Streamable HTTP with a bearer token. To use it from Android, put an HTTPS reverse proxy in front of the loopback listener and connect to the proxy’s `/mcp` URL.

```bash
python3 server/codebyte_mcp.py --workspace /path/to/project
# Set CODEBYTE_MCP_TOKEN in the server environment before starting HTTP mode.
python3 server/codebyte_mcp.py --workspace /path/to/project --http-port 8095
```

### Parallel agents and plugins

**Tools → Parallel specialists** launches up to ten read-only specialists using the selected model, followed by a coordinator that incorporates their results. Only the coordinator proposes edits or MCP calls. The default roles are Planner, Reviewer, and Maintainer.

Under **Tools → Add plugin manifest**, paste a version 1 or version 2 manifest, save it, and enable its guidance. A manifest can supply coordinator guidance, up to ten specialist roles, or both. The app reads declarations and instructions from the manifest.

```json
{
  "version": 1,
  "id": "review-project",
  "name": "Project Review",
  "instructions": "Include the shortest manual verification steps.",
  "roles": [
    {
      "name": "Reviewer",
      "instructions": "Check existing code for regression risks and suggest concrete tests."
    }
  ]
}
```

## Build and release

Requires JDK 17, Gradle 8.9, and Android SDK 35.

```bash
python3 -m unittest -v server.test_codebyte_mcp
gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

GitHub Actions runs the unit suites, verifies the APK’s signature and size, and checks the app’s Integrations screen on an API 35 emulator before publishing a debug-signed preview with its checksum.

### Preview status

Physical Android devices and live provider accounts still need verification. Native Git clone/push, on-device terminal, MCP OAuth, and stable release signing are pending. The companion MCP server runs separately.

When reporting a bug, include the app version, Android version, and steps to reproduce it. Remove API keys and private project details from logs and screenshots. [Open an issue](https://github.com/satyamtiwari00/CodeByte/issues/new)

The app is independent and is not affiliated with the supported API providers. See [third-party notices](THIRD_PARTY_NOTICES.md) for the Astryx-inspired Android interface.

Interested in contributing? See [CONTRIBUTING.md](CONTRIBUTING.md).
