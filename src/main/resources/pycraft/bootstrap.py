"""Runs one Code Block script in this Python process, connected to the mod. The mod starts it; it is not run by hand.

The mod listens on a local port and passes the port and a one-time code in the environment. This connects, proves
it was started by the mod by sending the code, receives the script, installs the `minecraft` library (whose
functions ask the mod over the same connection) and runs the script. print() and errors go to this process's
ordinary output, which the mod shows in the Code Block's console.
"""
import json
import os
import socket
import sys
import traceback

SCRIPT_ERROR_EXIT_CODE = 1
LIBRARY_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "minecraft_module.py")


class Bridge:
    """Sends each library request to the mod and waits for its answer, one line of JSON each way."""

    def __init__(self, connection):
        self._connection = connection
        self._replies = connection.makefile("r", encoding="utf-8", newline="\n")
        self._next_id = 0

    def send(self, message):
        self._connection.sendall((json.dumps(message) + "\n").encode("utf-8"))

    def receive(self):
        line = self._replies.readline()
        if not line:
            raise ConnectionError("Minecraft closed the connection to this script.")
        return json.loads(line)

    def request(self, operation, *arguments):
        self._next_id += 1
        self.send({"id": self._next_id, "op": operation, "args": list(arguments)})
        reply = self.receive()
        if "internal_error" in reply:
            raise RuntimeError("The mod could not answer " + operation + ": " + reply["internal_error"])
        return reply.get("result")

    def __getattr__(self, operation):
        # bridge.give("apple", 1) becomes the request "give" with those arguments
        return lambda *arguments: self.request(operation, *arguments)


def install_library(bridge):
    with open(LIBRARY_FILE, encoding="utf-8") as source:
        namespace = {"__name__": "minecraft_library"}
        exec(compile(source.read(), "<minecraft library>", "exec"), namespace)
    namespace["_install"](bridge)


def run_script(source):
    """Runs the script and returns whether it reached its end (or exit()) without an error."""
    script_globals = {"__name__": "__main__", "__builtins__": __builtins__}
    try:
        source = sys.modules["minecraft"]._translate_script(source)
        exec(compile(source, "script.py", "exec"), script_globals)
    except SystemExit:
        return True
    except BaseException:
        error_type, error, trace = sys.exc_info()
        # leave out this file's own frame, so the traceback starts at the script
        sys.stderr.write("".join(traceback.format_exception(error_type, error, trace.tb_next)))
        return False
    return True


def main():
    connection = socket.create_connection(("127.0.0.1", int(os.environ["PYCRAFT_PORT"])))
    bridge = Bridge(connection)
    bridge.send({"token": os.environ["PYCRAFT_TOKEN"]})
    script = bridge.receive()["script"]
    install_library(bridge)
    sys.argv = ["script.py"]
    succeeded = run_script(script)
    sys.stdout.flush()
    sys.stderr.flush()
    # the exit code tells the mod whether the script had an error
    sys.exit(0 if succeeded else SCRIPT_ERROR_EXIT_CODE)


if __name__ == "__main__":
    main()
