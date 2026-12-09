# CodeByte

CodeByte is a native Android coding workspace with local projects, AI-assisted editing, and configurable model APIs. Open [GitHub Releases](https://github.com/satyamtiwari00/CodeByte/releases) for the current Android preview APK and its SHA-256 checksum.

## Use CodeByte

1. Open **Settings** and select an API format. Enter a base URL, model ID, and API key if your provider requires one.
2. Open **Projects** to create or switch local workspaces. Under **Files**, import, edit, or search project files, or export a workspace ZIP.
3. Use **Agent** for proposed changes, **Plan** to discuss an implementation, and **Ask** to inspect or explain a project. Review proposed file changes before applying them.
4. Open **Tools** to add connectors, enable a plugin, or run parallel agents. The model receives data from the approved session. The app stores model and connector credentials in app-private storage encrypted with Android Keystore.

### Model APIs

| Format | Example base URL | Authentication | Streaming |
| --- | --- | --- | --- |
| OpenAI-compatible Chat Completions | `https://integrate.api.nvidia.com/v1` | Bearer API key, when required | Available |
| Anthropic Messages | `https://api.anthropic.com/v1` | API key via `x-api-key` | Available |
| Gemini generateContent | `https://generativelanguage.googleapis.com/v1beta` | API key via `x-goog-api-key` | JSON response |

Enter a model ID available to your API account. Compatible gateways must support text chat with the adapter’s request shape. Provider account access, credits, and model availability come from the provider.

### Connectors and MCP

- **MCP over Streamable HTTP.** Add the server’s HTTPS endpoint and an optional bearer token. Browse its tools, inspect input schemas, and send JSON arguments from Tools. Enable one MCP server to expose its catalog in an Agent session. CodeByte displays the destination and arguments for approval before each proposed tool call.
- **REST.** Save an HTTPS endpoint with optional bearer authentication and send GET or JSON POST requests. The GitHub preset starts with the GitHub repository API. Inspect a connector result before attaching it to your next conversation.
- **Companion MCP server.** The Python server exposes a read-only workspace listing and file reader. It supports stdio for desktop MCP clients and loopback Streamable HTTP with a bearer token. To use it from Android, put an HTTPS reverse proxy in front of the loopback listener and connect to the proxy’s `/mcp` URL.

```bash
python3 server/codebyte_mcp.py --workspace /path/to/project
# Set CODEBYTE_MCP_TOKEN in the server environment before starting HTTP mode.
python3 server/codebyte_mcp.py --workspace /path/to/project --http-port 8095
```

### Parallel agents and plugins

**Run parallel agents** launches up to three read-only specialists using the selected model, followed by a coordinator that incorporates their results. Only the coordinator proposes edits or MCP calls. The default roles are Planner, Reviewer, and Maintainer.

Under **Tools → Add plugin manifest**, paste a version 1 manifest, save it, and enable it. A manifest can supply coordinator guidance, up to three specialist roles, or both. The app reads declarations and instructions from the manifest.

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

GitHub Actions runs the unit suites, verifies the APK’s signature and size, and checks the app’s Integrations screen on an API 35 emulator before publishing a debug-signed preview with its checksum. A preview signed with a different key may require a fresh install. Export your workspace first if Android requires uninstalling an older build.

The current preview covers MCP tools over HTTPS with bearer authentication, declarative plugins, and local file editing. Native Git clone/push, device terminal execution, MCP OAuth and local stdio inside Android, and stable release signing are outside this preview. The companion server runs separately.

The app is independent and is not affiliated with the supported API providers. See [third-party notices](THIRD_PARTY_NOTICES.md) for the Astryx-inspired Android interface.
