import http.client
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import threading
import unittest

from server.codebyte_mcp import McpHttpServer, dispatch


def message(method, request_id=1, **params):
    return {"jsonrpc": "2.0", "id": request_id, "method": method, "params": params}


class WorkspaceMcpTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name).resolve()
        (self.root / "app.js").write_text("console.log('ok');")
        (self.root / ".env").write_text("test-fixture")
        (self.root / "token.txt").write_text("test-fixture")
        (self.root / "alias.js").symlink_to(self.root / "app.js")

    def test_read_and_list_scope(self):
        listing = dispatch(self.root, message("tools/call", name="workspace_list"))
        self.assertEqual(listing["result"]["content"][0]["text"], "app.js")
        request = message("tools/call", name="workspace_read", arguments={"path": "app.js"})
        self.assertIn("console.log", dispatch(self.root, request)["result"]["content"][0]["text"])
        for path in (".env", "token.txt", "alias.js", "../outside", "/etc/passwd"):
            request["params"]["arguments"]["path"] = path
            self.assertTrue(dispatch(self.root, request)["result"]["isError"], path)

    def test_prompt_and_workspace_resource(self):
        tools = dispatch(self.root, message("prompts/list"))
        self.assertEqual(tools["result"]["prompts"][0]["name"], "review_project")
        review = dispatch(self.root, message("prompts/get", name="review_project", arguments={"focus": "CSS"}))
        self.assertIn("Review CSS", review["result"]["messages"][0]["content"]["text"])
        resources = dispatch(self.root, message("resources/list"))
        uri = resources["result"]["resources"][0]["uri"]
        file_index = dispatch(self.root, message("resources/read", uri=uri))
        self.assertEqual(file_index["result"]["contents"][0]["text"], "app.js")
        self.assertIn("error", dispatch(self.root, message("resources/read", uri="file:///tmp/other")))

    def test_stdio_round_trip(self):
        server = Path(__file__).with_name("codebyte_mcp.py")
        requests = [message("initialize", protocolVersion="2025-06-18"),
                    {"jsonrpc": "2.0", "method": "notifications/initialized"},
                    message("tools/list", request_id=2)]
        result = subprocess.run([sys.executable, str(server), "--workspace", str(self.root)],
                                input="\n".join(map(json.dumps, requests)) + "\n", text=True,
                                capture_output=True, check=True, timeout=10)
        init, tools = map(json.loads, result.stdout.splitlines())
        self.assertEqual(init["result"]["protocolVersion"], "2025-06-18")
        self.assertEqual(tools["id"], 2)
        self.assertEqual(len(tools["result"]["tools"]), 2)

    def test_streamable_http_status_and_auth(self):
        with McpHttpServer(("127.0.0.1", 0), self.root, "test-token") as server:
            worker = threading.Thread(target=server.serve_forever, daemon=True)
            worker.start()
            self.addCleanup(server.shutdown)
            connection = http.client.HTTPConnection("127.0.0.1", server.server_port, timeout=5)
            self.addCleanup(connection.close)
            headers = {"Content-Type": "application/json", "Accept": "application/json, text/event-stream"}
            payload = json.dumps(message("initialize", protocolVersion="2025-06-18"))
            connection.request("POST", "/mcp", payload, headers)
            reply = connection.getresponse()
            self.assertEqual(reply.status, 401)
            reply.read()
            headers["Authorization"] = "Bearer test-token"
            connection.request("POST", "/mcp", payload, headers)
            reply = connection.getresponse()
            self.assertEqual(json.loads(reply.read())["result"]["protocolVersion"], "2025-06-18")
            headers["MCP-Protocol-Version"] = "2025-06-18"
            connection.request("POST", "/mcp", '{"jsonrpc":"2.0","method":"notifications/initialized"}', headers)
            reply = connection.getresponse()
            self.assertEqual(reply.status, 202)
            self.assertEqual(reply.read(), b"")
            connection.request("POST", "/mcp", json.dumps(message("tools/list")), headers)
            reply = connection.getresponse()
            self.assertEqual(len(json.loads(reply.read())["result"]["tools"]), 2)
            server.shutdown()
            worker.join(5)


if __name__ == "__main__":
    unittest.main()
