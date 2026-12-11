# CodeByte compatibility audit

Baseline: [main at 9385f4e](https://github.com/satyamtiwari00/CodeByte/tree/9385f4e), Android preview 0.9.0. The [baseline CI run](https://github.com/satyamtiwari00/CodeByte/actions/runs/48465237814) passed APK verification, API 35 emulator smoke testing, and preview publication. These rows describe the baseline, not future work. Physical phones and live accounts were not verified. Capabilities are grouped rather than counted as 185 separate modules.

| Area | Baseline status | Evidence and gap |
| --- | --- | --- |
| Android shell, branding, themes, drawer | Working and tested | API 35 smoke checks light/dark branding, settings, navigation, and launch. Broad device sizes and accessibility are not certified. |
| Core slash commands | Working and tested | The menu and `/mode` are exercised on the emulator. The baseline `/new` resets history. |
| Android attachments | Implemented but not fully tested | SAF picks UTF-8 text and PNG/JPEG/WebP; adapters have payload unit cases. No end-to-end picker and live vision tests. PDF, video and other binary handling are absent. |
| Provider profiles and discovery | Implemented but not fully tested | Profiles, manual IDs, Keystore and discovery exist. Baseline picker misses substrings after a provider prefix. Live authentication, quotas, and provider behavior are unverified. |
| Chat and provider context | Partially implemented | One history per project, capped at 60 messages; Activity recreation retains a draft but process-level recovery is not implemented. The provider receives heuristically clipped recent messages, not a token-counted context. Streaming transport reports progress; the UI does not show incremental text. |
| Separate session management | Not implemented | Baseline lacks create/switch/search/archive/rename/delete for multiple chats, as well as fork and share. |
| File workspace | Partially implemented | Projects, flat paths, import, edit, search, ZIP, review and atomic replacement exist. Directory tree, structured diffs, `AGENTS.md` support and Git/worktrees are not established. |
| Agent modes and specialists | Partially implemented | Agent/Plan/Ask and up to ten read-only foreground specialists exist, using a shared model; fan-out/order and the selector are tested. No durable execution, per-role models, or 20 running roles. |
| Declarative plugins and starter skill | Working and tested | Manifest, requested permissions and starter skill enable have fixture or smoke coverage. Supports CodeByte's own manifest, not executable OpenCode or Harness plugins. |
| Executable plugins and UI extensions | Not implemented | No isolated extension runtime, general hooks, plugin commands or custom UI execution. |
| Android MCP and REST | Partially implemented | Remote HTTPS MCP tool approval and prompt/resource browsing, REST connectors, and skill enablement exist; not full protocol or OAuth parity. |
| Companion MCP | Working and tested | Four Python tests cover stdio, HTTP status and auth, workspace reads, prompts, and resources. |
| Background jobs, image generation, browser/creator automation | Not implemented | No durable queue, verified image API, browser runtime, social platform workflow, or computer control. |
| Live APIs, remote MCP, desktop/stdio and persistent workloads | Requires an external service or server | Live providers may require accounts, keys and billing; remote MCP needs an available endpoint. Desktop commands or long-lived jobs need a separately configured runtime. |
| Desktop keyboard/binary parity and arbitrary app control | Not applicable to Android | Adapt user workflows to touch rather than copying desktop binaries or claiming control of unrelated apps. |

## Sources and licensing

- OpenCode official docs: [commands](https://opencode.ai/docs/commands/), [agents](https://opencode.ai/docs/agents/), [attachments](https://opencode.ai/docs/attachments/), [MCP](https://opencode.ai/docs/mcp-servers/), [plugins](https://opencode.ai/docs/plugins/).
- DeepSeek Harness [source and license](https://github.com/deepseek-ai/deepseek-harness) and [architecture](https://github.com/deepseek-ai/deepseek-harness/blob/master/docs/architecture.md). Its services, scoped registry, session settlements and optional UI nodes are architectural references, not interoperable CodeByte plugin APIs.
- CodeByte evidence: `app/build.gradle`, Android sources and JVM integration tests under `app/src`, `scripts/emulator-smoke.sh`, `server/test_codebyte_mcp.py`, [plugin docs](plugins.md), and the existing GitHub workflows. Baseline Java 17, Gradle 8.9, Android API 26 minimum/API 35 target, no declared third-party Android runtime libraries; JVM tests use JUnit and org.json.
- No project-wide license was found on the baseline. [Third-party notices](../THIRD_PARTY_NOTICES.md) already carry MIT attribution for Astryx material; that is not a license for the whole project. Keep existing notices and confirm the rights to all code/assets and any incorporated contributions before adding a project-level MIT license.
