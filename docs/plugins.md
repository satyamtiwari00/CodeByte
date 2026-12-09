# Build a CodeByte plugin

CodeByte packages are JSON manifests. Share a manifest as a file, then open **Tools → Import plugin or SKILL.md file** on Android. The app shows the capabilities before installation. A single package can provide any combination of model presets, MCP or REST connectors, Markdown skills, specialist roles, workflows, and editor profiles.

## Manifest version 2

```json
{
  "version": 2,
  "id": "project-toolkit",
  "name": "Project Toolkit",
  "instructions": "Include a concise verification checklist.",
  "providers": [
    {
      "name": "Example chat relay",
      "adapter": "custom-json",
      "url": "https://my-provider.example/generate",
      "model": "my-model",
      "custom": {
        "body": {"model": "${model}", "turns": "${messages}"},
        "response": "/result/text",
        "authHeader": "X-API-Key",
        "authPrefix": ""
      }
    }
  ],
  "connectors": [
    {
      "name": "Project MCP",
      "kind": "MCP",
      "url": "https://my-server.example/mcp",
      "authHeader": "Authorization"
    }
  ],
  "skills": [
    {
      "name": "Review changes",
      "markdown": "Review the relevant files, cite concrete risks, and propose verification steps."
    }
  ],
  "roles": [
    {
      "name": "Regression reviewer",
      "instructions": "Check behavior on older data and on narrow phone screens."
    }
  ]
}
```

### Provider profiles

Supported adapter IDs are `openai-chat`, `anthropic-messages`, `gemini-content`, `openai-responses`, and `custom-json`. For all except the custom adapter, set `url` to the base URL; CodeByte adds the adapter’s completion path. A custom provider uses its complete HTTPS POST URL and a JSON response.

A custom adapter replaces these **whole JSON string values** in its body template.

| Placeholder | Value |
| --- | --- |
| `${model}` | The active model ID |
| `${messages}` | An array of role/content objects |
| `${system}` | Joined system instructions |
| `${prompt}` | A text transcript of the conversation |

Set `response` to a JSON Pointer that selects the text, such as `/choices/0/message/content`. Configure the API key in the Android profile. Custom adapters use HTTPS, JSON POST, and optional header-based credentials. They currently return a single JSON response.

### Connectors and skills

- Connector `kind` is `MCP` or `REST`. CodeByte browses MCP tools, prompts, and resources over Streamable HTTP. Enable up to four MCP connectors for an agent session. Each proposed tool call shows its server and parameters for approval.
- Under **Tools → Browse connector catalog**, search the public MCP Registry or use installed connector presets. Registry entries may be operated by third parties. CodeByte displays the destination before setup.
- Under **Tools → Skills library**, open a skill and enable it for chat. A standalone `SKILL.md` can be opened from Android's file picker or pasted into the library. CodeByte imports the Markdown instructions. Bundled scripts and other files referenced by a skill are outside this version.
- A package's `instructions` and `roles` are enabled from its plugin menu. Parallel runs use up to ten roles. The built-in specialists fill remaining slots. Provider and connector entries become presets for user setup.

### Workflows and editor profiles

A version 2 package can include these additional entries.

```json
{
  "workflows": [
    {"id":"thorough-review","name":"Thorough review","workers":10,"toolRounds":3,
     "guidance":"Prioritize concrete issues and give verification steps."}
  ],
  "editors": [
    {"id":"phone-reader","name":"Phone reader","fontSize":18,"wrap":true,"syntax":true}
  ]
}
```

Choose an installed workflow under **Tools → Workflow**. It supplies the initial worker count (0–10), coordinator tool budget (0–4), and session guidance. Changing the worker count from Tools overrides the preset count. Choose an editor profile under **Files → Editor** to apply font size, line wrapping, and syntax highlighting.

Manifest version 1 is still accepted. Provider keys and connector credentials are entered in the app and stored with Android Keystore encryption. A plugin manifest contains data and instructions. Android screens, storage backends, and the sandbox are implemented in the application source. Extensions that run their own code can expose tools through a remote MCP service.
