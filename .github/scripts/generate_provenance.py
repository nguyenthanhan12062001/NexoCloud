#!/usr/bin/env python3
"""
Generates traceable build provenance metadata linking artifacts to both
application version (version.json) and workflow lifecycle version (workflow-version.json).
"""
import hashlib
import json
import os
import sys
from pathlib import Path


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    root = Path(__file__).resolve().parents[2]
    app_ver = json.loads((root / "version.json").read_text(encoding="utf-8"))
    wf_ver = json.loads((root / "workflow-version.json").read_text(encoding="utf-8"))

    channel = os.environ.get("VERSION_CHANNEL", app_ver.get("activeChannel", "stable")).lower()
    channel_data = app_ver.get(channel, {})

    artifacts = []
    for arg in sys.argv[1:]:
        p = Path(arg)
        if p.exists() and p.is_file():
            artifacts.append({
                "file": p.name,
                "sizeBytes": p.stat().st_size,
                "sha256": sha256_file(p)
            })

    provenance = {
        "schemaVersion": 1,
        "appVersion": {
            "channel": channel,
            "versionName": channel_data.get("versionName"),
            "versionCode": channel_data.get("versionCode"),
            "tag": channel_data.get("tag")
        },
        "workflow": {
            "workflowVersion": wf_ver.get("workflowVersion"),
            "workflowName": os.environ.get("GITHUB_WORKFLOW", "local"),
            "workflowRef": os.environ.get("GITHUB_WORKFLOW_REF", ""),
            "runId": os.environ.get("GITHUB_RUN_ID", ""),
            "runNumber": os.environ.get("GITHUB_RUN_NUMBER", "")
        },
        "source": {
            "repository": os.environ.get("GITHUB_REPOSITORY", ""),
            "commitSha": os.environ.get("GITHUB_SHA", ""),
            "gitRef": os.environ.get("GITHUB_REF", "")
        },
        "artifacts": artifacts
    }

    out_path = Path("build-provenance.json")
    out_path.write_text(json.dumps(provenance, indent=2), encoding="utf-8")
    print(f"Wrote {out_path} for {channel} v{channel_data.get('versionName')}")


if __name__ == "__main__":
    main()
