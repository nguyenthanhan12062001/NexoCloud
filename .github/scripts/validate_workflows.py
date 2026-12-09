#!/usr/bin/env python3
"""
Validates GitHub Actions workflow YAML files, job dependency graphs,
permission/secret deltas, and compatibility against workflow-version.json.
"""
import json
import os
import re
import subprocess
import sys
from pathlib import Path

try:
    import yaml
except ImportError:
    yaml = None


def run_git(args):
    proc = subprocess.run(["git"] + args, capture_output=True, text=True)
    return proc.returncode, proc.stdout.strip(), proc.stderr.strip()


def load_yaml_files(workflows_dir: Path):
    files = sorted(list(workflows_dir.glob("*.yml")) + list(workflows_dir.glob("*.yaml")))
    if not files:
        raise RuntimeError(f"No workflow files found in {workflows_dir}")
    parsed = {}
    for f in files:
        raw = f.read_text(encoding="utf-8")
        if yaml is not None:
            data = yaml.safe_load(raw)
            if not isinstance(data, dict):
                raise RuntimeError(f"Invalid YAML root mapping in {f}")
            parsed[f.name] = data
        else:
            # Fallback structural check when PyYAML is unavailable locally
            if "jobs:" not in raw:
                raise RuntimeError(f"Missing 'jobs:' section in {f}")
            parsed[f.name] = {"raw": raw}
    return parsed


def validate_jobs_and_dependencies(parsed):
    errors = []
    for name, data in parsed.items():
        if "raw" in data:
            continue
        jobs = data.get("jobs")
        if not isinstance(jobs, dict) or not jobs:
            errors.append(f"{name}: 'jobs' must be a non-empty mapping.")
            continue
        job_ids = set(jobs.keys())
        for job_id, job_cfg in jobs.items():
            if not isinstance(job_cfg, dict):
                errors.append(f"{name} -> {job_id}: job definition must be a mapping.")
                continue
            needs = job_cfg.get("needs")
            if needs:
                dep_list = [needs] if isinstance(needs, str) else list(needs)
                for dep in dep_list:
                    if dep not in job_ids:
                        errors.append(f"{name} -> {job_id}: unknown 'needs' dependency '{dep}'.")
            if "uses" not in job_cfg and "steps" not in job_cfg:
                errors.append(f"{name} -> {job_id}: must define either 'steps' or reusable 'uses'.")
    return errors


def detect_sensitive_or_breaking_changes(base_ref: str):
    code, diff_out, _ = run_git(["diff", "--unified=0", base_ref, "HEAD", "--", ".github/"])
    if code != 0 or not diff_out:
        return []
    findings = []
    for line in diff_out.splitlines():
        if line.startswith("+") or line.startswith("-"):
            if any(tok in line for tok in ["permissions:", "secrets:", "workflow_call:", "inputs:", "outputs:"]):
                findings.append(line)
    return findings


def main():
    root = Path(__file__).resolve().parents[2]
    wf_meta_path = root / "workflow-version.json"
    if not wf_meta_path.exists():
        print("ERROR: workflow-version.json missing", file=sys.stderr)
        sys.exit(1)

    wf_meta = json.loads(wf_meta_path.read_text(encoding="utf-8"))
    wf_version = wf_meta.get("workflowVersion", "")
    tag_prefix = wf_meta.get("tagPrefix", "")
    if not re.match(r"^\d+\.\d+\.\d+$", wf_version):
        print(f"ERROR: Invalid workflowVersion '{wf_version}'", file=sys.stderr)
        sys.exit(1)
    if not tag_prefix.startswith("workflow-"):
        print(f"ERROR: workflow tagPrefix must begin with 'workflow-', got '{tag_prefix}'", file=sys.stderr)
        sys.exit(1)

    parsed = load_yaml_files(root / ".github" / "workflows")
    dep_errors = validate_jobs_and_dependencies(parsed)
    if dep_errors:
        for err in dep_errors:
            print(f"ERROR: {err}", file=sys.stderr)
        sys.exit(1)

    base_ref = os.environ.get("WORKFLOW_COMPARE_BASE", "")
    if base_ref:
        changes = detect_sensitive_or_breaking_changes(base_ref)
        if changes:
            print("NOTICE: Sensitive/contract lines changed in .github/:")
            for c in changes[:20]:
                print(f"  {c}")

    print(f"Workflow validation passed ({len(parsed)} workflows, workflowVersion={wf_version}).")


if __name__ == "__main__":
    main()
