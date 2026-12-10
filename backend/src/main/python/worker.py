import json
import sys
import time
import uuid

MAX_REQUEST_BYTES = 65_536
MAX_SOURCE_CHARS = 20_000
MAX_OUTPUT_BYTES = 16_384
TRUNCATION_MARKER = "[output truncated]"


class BoundedOutput:
    encoding = "utf-8"

    def __init__(self):
        self.data = bytearray()
        self.truncated = False

    def write(self, text):
        if not isinstance(text, str):
            raise TypeError(f"write() argument must be str, not {type(text).__name__}")
        encoded = text.encode("utf-8", errors="replace")
        remaining = MAX_OUTPUT_BYTES - len(self.data)
        if len(encoded) <= remaining:
            self.data.extend(encoded)
        else:
            marker = TRUNCATION_MARKER.encode("utf-8")
            prefix_limit = max(0, MAX_OUTPUT_BYTES - len(marker))
            if len(self.data) > prefix_limit:
                del self.data[prefix_limit:]
            else:
                self.data.extend(encoded[:prefix_limit - len(self.data)])
            self.data.extend(marker)
            self.truncated = True
        return len(text)

    def flush(self):
        pass

    def isatty(self):
        return False

    def getvalue(self):
        return self.data.decode("utf-8", errors="replace")


def fail_request():
    sys.exit(2)


def main():
    request_bytes = sys.stdin.buffer.read(MAX_REQUEST_BYTES + 1)
    if len(request_bytes) > MAX_REQUEST_BYTES:
        fail_request()
    try:
        request = json.loads(request_bytes)
    except (UnicodeDecodeError, json.JSONDecodeError):
        fail_request()
    if (
        not isinstance(request, dict)
        or request.get("language") != "python"
        or not isinstance(request.get("code"), str)
        or not request["code"].strip()
        or len(request["code"]) > MAX_SOURCE_CHARS
    ):
        fail_request()

    execution_id = request.get("executionId")
    if not isinstance(execution_id, str) or not execution_id:
        execution_id = str(uuid.uuid4())
    output = BoundedOutput()
    response_stream = sys.stdout
    previous_stdout, previous_stderr = sys.stdout, sys.stderr
    started = time.perf_counter_ns()
    error = None
    status = "SUCCESS"
    try:
        sys.stdout = output
        sys.stderr = output
        sys.__stdout__ = output
        sys.__stderr__ = output
        scope = {"__name__": "__main__"}
        exec(compile(request["code"], "<polyglotmesh>", "exec"), scope, scope)
    except SyntaxError as exception:
        status = "ERROR"
        error = f"Python syntax error: {exception.msg} (line {exception.lineno or 1})"
    except BaseException as exception:
        status = "ERROR"
        detail = str(exception).strip()
        error = f"Python execution failed: {type(exception).__name__}"
        if detail:
            error += f": {detail}"
    finally:
        sys.stdout, sys.stderr = previous_stdout, previous_stderr
        sys.__stdout__, sys.__stderr__ = previous_stdout, previous_stderr

    if error and len(error) > 300:
        error = error[:300]
    response = {
        "executionId": execution_id,
        "language": "python",
        "status": status,
        "output": output.getvalue(),
        "error": error,
        "executionTimeMs": (time.perf_counter_ns() - started) // 1_000_000,
    }
    response_stream.write(json.dumps(response, separators=(",", ":")))
    response_stream.flush()


if __name__ == "__main__":
    main()
