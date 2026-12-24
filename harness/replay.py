"""Export a self-contained, offline tick inspector from a local trace."""
import json
from pathlib import Path
from .episode import frames


def export(folder, output):
    data=json.dumps(list(frames(folder)),separators=(",",":")).replace("<","\\u003c")
    template=Path(__file__).with_name("viewer.html").read_text(encoding="utf8")
    Path(output).write_text(template.replace("/*TRACE*/[]",data),encoding="utf8")
