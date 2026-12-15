#!/usr/bin/env python3
"""Compare provider registry names only. No media requests or extractor imports."""
import argparse
import re
from pathlib import Path

ALIASES = {"kickassanime": "kaa"}

def registry(readme):
    section = readme.split("### Provider routes", 1)[1].split("### Embed extractors", 1)[0]
    routes = set(re.findall(r"\|\s*`([a-z0-9]+)`\s*\|", section))
    if not routes:
        raise ValueError("No upstream routes found")
    return routes

def local_registry(source):
    section = source.split("val anivexaProviders = listOf(", 1)[1].split("\n    )", 1)[0]
    return set(re.findall(r'"([a-z0-9]+)"', "\n".join(line.split("//", 1)[0] for line in section.splitlines())))

def main():
    p = argparse.ArgumentParser()
    p.add_argument("upstream", type=Path)
    p.add_argument("local", type=Path)
    args = p.parse_args()
    upstream = {ALIASES.get(v, v) for v in registry(args.upstream.read_text(encoding="utf-8"))}
    local = local_registry(args.local.read_text(encoding="utf-8"))
    print("### Anivexa provider registry review")
    print("Existing routes: " + ", ".join(sorted(upstream & local)))
    print("Missing routes (review required, not enabled): " + ", ".join(sorted(upstream - local)))
    print("Local-only routes (preserved): " + ", ".join(sorted(local - upstream)))
    print("Registry presence does not verify playback, authorization, or redistribution rights.")

if __name__ == "__main__":
    main()
