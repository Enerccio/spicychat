#!/usr/bin/env python3
"""Writes the Swift types of the app's calls (SpicyProtocol.swift) from the JSON Schemas of the server.

    tools/swift_protocol.py          writes the file
    tools/swift_protocol.py --check  fails when the file is not what the schemas say
"""
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SCHEMAS = ROOT / "spicychat-server/src/main/resources/joi-protocol/schemas"
OUT = ROOT / "spicychat-ios/Packages/SpicyApp/Sources/SpicyApp/SpicyProtocol.swift"
KEYWORDS = {"where", "in", "for", "is", "as", "default", "case", "class"}
PLAIN = {"string": "String", "integer": "Int", "number": "Double", "boolean": "Bool"}


def swift(prop):
    """The Swift type and whether it may be null."""
    if "anyOf" in prop:
        return swift(prop["anyOf"][0])[0], True
    if "$ref" in prop:
        return prop["$ref"].removesuffix(".schema.json"), False
    kind = prop["type"]
    null = isinstance(kind, list)
    if null:
        kind = next(k for k in kind if k != "null")
    if kind == "array":
        return "[" + swift(prop["items"])[0] + "]", null
    return ("Date" if prop.get("format") == "date-time" else PLAIN[kind]), null


def main():
    out = ["// Written by tools/swift_protocol.py from the JSON Schemas of the server. Do not edit.", "", "import Foundation", ""]
    for file in sorted(SCHEMAS.glob("*.schema.json")):
        schema = json.loads(file.read_text())
        fields = []
        for name, prop in schema["properties"].items():
            kind, null = swift(prop)
            fields.append((f"`{name}`" if name in KEYWORDS else name, kind, null or name not in schema.get("required", []), prop.get("description", "")))
        out += [f"/// {schema['description']}", f"public struct {schema['title']}: Codable, Hashable, Sendable {{"]
        for name, kind, null, text in fields:
            out += [f"    /// {text}", f"    public var {name}: {kind}{'?' if null else ''}"]
        args = ", ".join(f"{name}: {kind}{'? = nil' if null else ''}" for name, kind, null, _ in fields)
        out += ["", f"    public init({args}) {{"] + [f"        self.{name} = {name}" for name, *_ in fields] + ["    }", "}", ""]
    text = "\n".join(out)
    if "--check" in sys.argv:
        if not OUT.exists() or OUT.read_text() != text:
            sys.exit(f"{OUT.relative_to(ROOT)} is not what the schemas say: run tools/swift_protocol.py")
        return
    OUT.write_text(text)


main()
