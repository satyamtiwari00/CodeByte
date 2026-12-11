#!/usr/bin/env python3
"""Read-only CodeByte workspace tools over MCP stdio or Streamable HTTP."""

import argparse
import hmac
import json
import os
from pathlib import Path
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

VERSION = "2025-06-18"
VERSIONS = {"2025-03-26", VERSION, "2025-11-25"}
MAX_MESSAGE = 128 * 1024
MAX_FILES = 200
MAX_TEXT_BYTES = 32 * 1024
SKIP = {"node_modules", "vendor", "dist", "build", "target", "__pycache__"}
SENSITIVE = ("secret", "credential", "password", "token", "private_key")
KEY_TYPES = {".pem", ".key", ".p12", ".pfx", ".jks", ".keystore", ".pkcs12"}


def shareable(relative):
    return (not any(part.startswith(".") or part.casefold() in SKIP
                    or any(word in part.casefold() for word in SENSITIVE)
                    for part in relative.parts)
            and relative.suffix.casefold() not in KEY_TYPES)


def workspace_file(root, value):
    if not isinstance(value, str) or len(value) > 512 or "\\" in value:
        raise ValueError("Supply a relative workspace file path")
    path = Path(value)
    if path.is_absolute() or ".." in path.parts or not shareable(path):
        raise ValueError("Path is unavailable")
    file = root / path
    if file.resolve() != file or not file.is_file():
        raise ValueError("Path is unavailable")
    return file


def list_files(root):
    result = []
    visited = 0
    for directory, subdirectories, files in os.walk(root, followlinks=False):
        visited += 1
        if visited > 1000:
            break
        current = Path(directory)
        subdirectories[:] = sorted(name for name in subdirectories
                                   if not (current / name).is_symlink()
                                   and shareable((current / name).relative_to(root)))
        for name in sorted(files):
            file = current / name
            relative = file.relative_to(root)
            if shareable(relative) and not file.is_symlink() and file.is_file():
                result.append(relative.as_posix())
                if len(result) == MAX_FILES:
                    return result
    return result


TOOLS = [
    {"name": "workspace_list", "description": "List up to 200 shareable workspace file paths.",
     "inputSchema": {"type": "object", "additionalProperties": False},
     "annotations": {"readOnlyHint": True}},
    {"name": "workspace_read", "description": "Read a permitted UTF-8 workspace file excerpt.",
     "inputSchema": {"type": "object", "properties": {"path": {"type": "string", "maxLength": 512}},
                     "required": ["path"], "additionalProperties": False},
     "annotations": {"readOnlyHint": True}},
]


WORKSPACE_INDEX = "codebyte://workspace/file-list"
REVIEW_PROMPT = {
    "name": "review_project",
    "description": "Review a workspace change and suggest verification steps.",
    "arguments": [{"name": "focus", "description": "Area or change to focus on", "required": False}],
}


def prompts(method, params):
    if method == "prompts/list":
        return {"prompts": [REVIEW_PROMPT]}
    arguments = params.get("arguments", {})
    if params.get("name") != "review_project" or not isinstance(arguments, dict):
        raise ValueError("Unknown prompt or arguments")
    focus = arguments.get("focus", "the current change")
    if not isinstance(focus, str) or len(focus) > 512:
        raise ValueError("Invalid focus argument")
    text = f"Review {focus}. Cite file paths for concrete findings and list practical verification steps."
    return {"description": REVIEW_PROMPT["description"],
            "messages": [{"role": "user", "content": {"type": "text", "text": text}}]}


def resources(root, method, params):
    if method == "resources/list":
        return {"resources": [{"uri": WORKSPACE_INDEX, "name": "Workspace file list",
                               "mimeType": "text/plain"}]}
    if params.get("uri") != WORKSPACE_INDEX:
        raise ValueError("Unknown resource URI")
    return {"contents": [{"uri": WORKSPACE_INDEX, "mimeType": "text/plain",
                          "text": "\n".join(list_files(root))}]}


def content(text, failed=False):
    return {"content": [{"type": "text", "text": text}], "isError": failed}


def call_tool(root, name, arguments):
    if not isinstance(arguments, dict):
        return content("Expected an arguments object", True)
    if name == "workspace_list" and not arguments:
        return content("\n".join(list_files(root)))
    if name == "workspace_read" and arguments.keys() == {"path"}:
        try:
            with workspace_file(root, arguments["path"]).open("rb") as file:
                raw = file.read(MAX_TEXT_BYTES + 1)
            excerpt = raw[:MAX_TEXT_BYTES].decode("utf-8", errors="replace")
            if "\0" in excerpt:
                return content("Binary files are unavailable", True)
            if len(raw) > MAX_TEXT_BYTES:
                excerpt += "\n[truncated by CodeByte MCP]"
            return content(excerpt)
        except (OSError, ValueError, RuntimeError):
            return content("Unable to read this workspace file", True)
    return content("Unknown tool or invalid arguments", True)


def error(request_id, code, message):
    return {"jsonrpc": "2.0", "id": request_id, "error": {"code": code, "message": message}}


def dispatch(root, request):
    if not isinstance(request, dict) or request.get("jsonrpc") != "2.0":
        return error(None, -32600, "Invalid request")
    method = request.get("method")
    request_id = request.get("id")
    if not isinstance(method, str) or "id" in request and (
            isinstance(request_id, bool) or not isinstance(request_id, (str, int))):
        return error(None, -32600, "Invalid request")
    if "id" not in request:
        return None
    params = request.get("params", {})
    if not isinstance(params, dict):
        return error(request_id, -32602, "Invalid params")
    if method == "initialize":
        requested = params.get("protocolVersion")
        version = requested if isinstance(requested, str) and requested in VERSIONS else VERSION
        result = {"protocolVersion": version, "capabilities": {"tools": {}, "prompts": {}, "resources": {}},
                  "serverInfo": {"name": "CodeByte Workspace", "version": "0.5.0"}}
    elif method == "ping":
        result = {}
    elif method == "tools/list":
        result = {"tools": TOOLS}
    elif method == "tools/call":
        result = call_tool(root, params.get("name"), params.get("arguments", {}))
    elif method in {"prompts/list", "prompts/get", "resources/list", "resources/read"}:
        try:
            result = prompts(method, params) if method.startswith("prompts/") else resources(root, method, params)
        except ValueError as problem:
            return error(request_id, -32602, str(problem))
    else:
        return error(request_id, -32601, "Method not found")
    return {"jsonrpc": "2.0", "id": request_id, "result": result}


def stdio(root):
    while True:
        line = sys.stdin.buffer.readline(MAX_MESSAGE + 1)
        if not line:
            return
        if len(line) > MAX_MESSAGE:
            while line and not line.endswith(b"\n"):
                line = sys.stdin.buffer.readline(MAX_MESSAGE + 1)
            response = error(None, -32700, "Request exceeds the size limit")
        else:
            try:
                response = dispatch(root, json.loads(line))
            except (ValueError, UnicodeError, RecursionError):
                response = error(None, -32700, "Parse error")
        if response is not None:
            print(json.dumps(response, ensure_ascii=True), flush=True)


class McpHttpServer(ThreadingHTTPServer):
    daemon_threads = True

    def __init__(self, address, root, token):
        super().__init__(address, McpHttpHandler)
        self.root = root
        self.token = ("Bearer " + token).encode("utf-8")


class McpHttpHandler(BaseHTTPRequestHandler):
    def setup(self):
        self.request.settimeout(15)
        super().setup()

    def reply(self, status, message=None, authenticate=False):
        body = b"" if message is None else json.dumps(message).encode("utf-8")
        self.send_response(status)
        if authenticate:
            self.send_header("WWW-Authenticate", "Bearer")
        if body:
            self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if body:
            self.wfile.write(body)

    def authorized(self):
        if self.path != "/mcp":
            self.reply(404)
        elif self.headers.get("Origin"):
            self.reply(403)
        elif not hmac.compare_digest(self.headers.get("Authorization", "").encode("utf-8"), self.server.token):
            self.reply(401, authenticate=True)
        else:
            return True
        return False

    def do_GET(self):
        if self.authorized():
            self.reply(405)

    def do_POST(self):
        if not self.authorized():
            return
        if self.headers.get("MCP-Protocol-Version", "2025-03-26") not in VERSIONS:
            self.reply(400)
            return
        if self.headers.get_content_type() != "application/json":
            self.reply(415)
            return
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if not 0 < length <= MAX_MESSAGE:
                self.reply(413)
                return
            request = json.loads(self.rfile.read(length))
        except (ValueError, UnicodeError, RecursionError):
            self.reply(400, error(None, -32700, "Parse error"))
            return
        response = dispatch(self.server.root, request)
        self.reply(202 if response is None else 200, response)

    def log_message(self, format, *args):
        pass


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--workspace", type=Path, required=True)
    parser.add_argument("--http-port", type=int, help="Serve /mcp on 127.0.0.1 instead of stdio")
    args = parser.parse_args()
    root = args.workspace.resolve()
    if not root.is_dir():
        parser.error("--workspace must be an existing directory")
    if args.http_port is None:
        stdio(root)
        return
    token = os.environ.get("CODEBYTE_MCP_TOKEN", "")
    if not token or "\r" in token or "\n" in token:
        parser.error("Set CODEBYTE_MCP_TOKEN to a bearer token")
    with McpHttpServer(("127.0.0.1", args.http_port), root, token) as server:
        print(f"CodeByte MCP is listening on 127.0.0.1:{server.server_port}/mcp", file=sys.stderr)
        server.serve_forever()


if __name__ == "__main__":
    main()
