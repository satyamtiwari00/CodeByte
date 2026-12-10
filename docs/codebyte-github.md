# Use GitHub to maintain CodeByte from Android

## Connect the read-only tools

1. In [GitHub's fine-grained token settings](https://github.com/settings/personal-access-tokens/new), create a short-lived token. Choose `satyamtiwari00` as resource owner, select **Only select repositories → CodeByte**, and grant **Contents: Read-only**. Add **Issues: Read-only** or **Pull requests: Read-only** only if you need those lookups. Do not grant write permissions. [GitHub token guide](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/managing-your-personal-access-tokens)
2. In CodeByte, open **Tools → CodeByte on GitHub → Connect GitHub read only**. Paste the token into the masked GitHub token field and choose **Save and enable**. Do not put it in chat, model settings, project files or a plugin manifest.
3. Select the saved connector and **Browse MCP tools** to check that GitHub accepted it. Choose `get_file_contents`; its sample arguments target CodeByte's README. Selecting **Send tool call** sends the arguments to GitHub. If authentication fails, check expiration, repository selection and permissions or revoke and replace the token in GitHub settings.

The token is stored in the existing Android Keystore-encrypted integration store, not given to the model, and is sent only to the fixed [official read-only endpoint](https://github.com/github/github-mcp-server/blob/main/docs/server-configuration.md#read-only-mode). This preset additionally rejects other repositories and tools outside its read allowlist in the app. Each model-requested tool call still asks permission; allowed lookup results may go to your model provider. This setup does not implement OAuth. Existing generic connector settings are not changed. While the `codebyte-source` project is active, the model can use only this CodeByte connector; other enabled MCP servers are not sent to it in this workspace.

## Improve a local copy using your configured model

1. In the same menu, choose **Import public CodeByte source → Download**. This downloads the public main-branch source ZIP without credentials into a new `codebyte-source` project. It does not overwrite an existing project. A ZIP snapshot has no Git history, remote sync, or commit metadata.
2. In that project, type **`/codebyte`**. It drafts a request in Agent mode; add your own requirement, select your model (if needed), then tap **Send**. This is a normal model request and uses your provider's limits. For remote file read requests, the selected GitHub connector must be enabled. Review and approve each proposed local file replacement before it is applied.
3. **Files → Export workspace ZIP** packages the local workspace. Review the changes outside the app and bring them to a separate GitHub branch for build, tests and release. The preset and workflow do **not** push, open pull requests, run terminal commands, replace the installed APK, or report tests that did not run.

No GitHub token is needed for public source import or purely local file editing. A configured model is needed for AI suggestions. Live GitHub authentication depends on your account and token. No new paid service is required for the import itself.
