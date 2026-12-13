#!/usr/bin/env python3
"""
Generates a differential Markdown report comparing base vs PR head
recompilation error counts and test suite failure counts for a decompiler
across tested OSS projects.
"""

import argparse
import glob
import json
import os
import sys

DECOMPILER_PATH_MAP = {
    "decompilers/cfr/": "CFR-0.152",
    "decompilers/cfr-nbauma109/": "CFR-nbauma109",
    "decompilers/procyon/": "Procyon-0.6.0",
    "decompilers/procyon-nbauma109/": "Procyon-nbauma109",
    "decompilers/jadx/": "JADX",
    "decompilers/fernflower/": "Fernflower",
    "decompilers/vineflower/": "Vineflower",
    "decompilers/jd-core-v0/": "JD-Core-v0",
    "external/jd-core-v0": "JD-Core-v0",
    "decompilers/jd-core-v0-nbauma109/": "JD-Core-v0-nbauma109",
    "decompilers/jd-core/": "JD-Core-1.1.3",
    "decompilers/jd-core-nbauma109/": "JD-Core-nbauma109",
    "external/Krakatau": "Krakatau",
}


def detect_decompilers(changed_files):
    found = []
    for f in changed_files:
        for prefix, name in DECOMPILER_PATH_MAP.items():
            if f.startswith(prefix) and name not in found:
                found.append(name)
    return found


def load_summaries(report_dir, decompiler):
    summaries = {}
    for path in glob.glob(os.path.join(report_dir, "*-summary.json")):
        with open(path, "r", encoding="utf-8") as fh:
            data = json.load(fh)
        if data.get("decompiler") == decompiler:
            summaries[data["project"]] = data
    return summaries


def status_symbol(base_val, head_val):
    if head_val < base_val:
        return "✅"
    if head_val > base_val:
        return "❌"
    return "➖"


def format_diff(base_val, head_val):
    diff = head_val - base_val
    sign = "+" if diff > 0 else ""
    return f"{status_symbol(base_val, head_val)} {base_val} → {head_val} ({sign}{diff})"


def generate_markdown(decompiler, base_dir, head_dir):
    base_map = load_summaries(base_dir, decompiler)
    head_map = load_summaries(head_dir, decompiler)
    projects = sorted(set(base_map.keys()) | set(head_map.keys()))

    lines = [
        f"## Differential Report for `{decompiler}`",
        "",
        "| OSS Project | Recompilation Errors | Test Suite Failures |",
        "| --- | --- | --- |",
    ]

    total_base_err = 0
    total_head_err = 0
    total_base_fail = 0
    total_head_fail = 0

    for proj in projects:
        b = base_map.get(proj)
        h = head_map.get(proj)
        if b is None or h is None:
            missing_side = "base" if b is None else "head"
            lines.append(f"| `{proj}` | ⚠️ missing {missing_side} | ⚠️ missing {missing_side} |")
            continue

        b_err = b["recompilationErrors"]
        h_err = h["recompilationErrors"]
        b_fail = b["testFailures"]
        h_fail = h["testFailures"]

        total_base_err += b_err
        total_head_err += h_err
        total_base_fail += b_fail
        total_head_fail += h_fail

        lines.append(
            f"| `{proj}` | {format_diff(b_err, h_err)} | {format_diff(b_fail, h_fail)} |"
        )

    lines.append(
        f"| **Total** | **{format_diff(total_base_err, total_head_err)}** | **{format_diff(total_base_fail, total_head_fail)}** |"
    )
    lines.append("")
    lines.append(
        "_Legend: ✅ decreased · ❌ increased · ➖ unchanged. "
        "Javac eager error reporting (`-Xmaxerrs 10000 -XDcompilePolicy=simple -XDshould-stop.ifError=FLOW`) is enabled; "
        "unrun test suites count as the baseline maximum test failures._"
    )
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description="Generate decompiler differential report.")
    subparsers = parser.add_subparsers(dest="command", required=True)

    detect_p = subparsers.add_parser("detect", help="Detect changed decompilers from file list")
    detect_p.add_argument("--json", action="store_true", help="Output as JSON array")
    detect_p.add_argument("files", nargs="*", help="Changed file paths")

    report_p = subparsers.add_parser("report", help="Generate differential markdown report")
    report_p.add_argument("--decompiler", required=True, help="Decompiler name")
    report_p.add_argument("--base-dir", required=True, help="Directory with base summary.json files")
    report_p.add_argument("--head-dir", required=True, help="Directory with head summary.json files")
    report_p.add_argument("--output", help="Optional output markdown file")

    args = parser.parse_args()
    if args.command == "detect":
        detected = detect_decompilers(args.files)
        if args.json:
            print(json.dumps(detected))
        else:
            for d in detected:
                print(d)
    elif args.command == "report":
        md = generate_markdown(args.decompiler, args.base_dir, args.head_dir)
        if args.output:
            with open(args.output, "w", encoding="utf-8") as fh:
                fh.write(md)
        else:
            sys.stdout.write(md)


if __name__ == "__main__":
    main()
