"""Untrusted JS has no Python callbacks or filesystem/network bindings."""

import json
import sys
import quickjs

ctx = quickjs.Context()
ctx.set_memory_limit(16 << 20)
ctx.set_max_stack_size(256 << 10)
ctx.set_time_limit(0.1)
try:
    helpers, code = json.loads(sys.stdin.readline())
    if helpers:
        ctx.eval(helpers)
    ctx.eval(code)
    decide = ctx.eval("(o) => JSON.stringify(act(o))")
    if ctx.eval("typeof act") != "function":
        raise ValueError("Expected function act(o)")
    print("ready", flush=True)
    for line in sys.stdin:
        result = decide(ctx.parse_json(line))
        if not isinstance(result, str) or len(result) > 2048:
            raise ValueError("Expected small JSON action")
        print(json.dumps({"action": result}), flush=True)
except Exception as exc:
    print(json.dumps({"error": str(exc)[:500]}), flush=True)
