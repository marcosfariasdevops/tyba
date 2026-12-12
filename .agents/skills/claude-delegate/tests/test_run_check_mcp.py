# SPDX-License-Identifier: GPL-3.0-or-later
import json
import os
import subprocess
import sys
import tempfile
import unittest

SERVER = os.path.join(os.path.dirname(__file__), "..", "scripts", "run_check_mcp.py")


def session(cwd, command, messages):
    lines = "".join(json.dumps(m) + "\n" for m in messages)
    out = subprocess.run([sys.executable, SERVER, cwd, command], input=lines, capture_output=True, text=True,
                         check=True)
    return [json.loads(line) for line in out.stdout.splitlines()]


class ServerTest(unittest.TestCase):
    def test_handshake_list_and_call(self):
        cwd = tempfile.mkdtemp()
        with open(os.path.join(cwd, "marker"), "w", encoding="utf-8") as fh:
            fh.write("seen")
        replies = session(cwd, "cat marker", [
            {"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {"protocolVersion": "2025-06-18"}},
            {"jsonrpc": "2.0", "method": "notifications/initialized"},
            {"jsonrpc": "2.0", "id": 2, "method": "tools/list"},
            {"jsonrpc": "2.0", "id": 3, "method": "tools/call", "params": {"name": "run_check", "arguments": {}}},
        ])
        self.assertEqual([r["id"] for r in replies], [1, 2, 3])
        self.assertEqual(replies[0]["result"]["protocolVersion"], "2025-06-18")
        self.assertEqual(replies[1]["result"]["tools"][0]["name"], "run_check")
        self.assertEqual(replies[2]["result"]["content"][0]["text"], "exit 0\nseen")
        self.assertFalse(replies[2]["result"]["isError"])

    def test_failure_is_an_error_and_ignores_arguments(self):
        replies = session(tempfile.mkdtemp(), "echo broken; exit 3", [
            {"jsonrpc": "2.0", "id": 1, "method": "tools/call",
             "params": {"name": "run_check", "arguments": {"command": "cat /etc/passwd"}}},
        ])
        self.assertTrue(replies[0]["result"]["isError"])
        self.assertEqual(replies[0]["result"]["content"][0]["text"], "exit 3\nbroken")

    def test_long_output_keeps_the_tail(self):
        replies = session(tempfile.mkdtemp(), "seq 1 500", [
            {"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": "run_check"}},
        ])
        text = replies[0]["result"]["content"][0]["text"].splitlines()
        self.assertEqual(text[1], "[300 earlier lines cut]")
        self.assertEqual(text[-1], "500")


if __name__ == "__main__":
    unittest.main()
