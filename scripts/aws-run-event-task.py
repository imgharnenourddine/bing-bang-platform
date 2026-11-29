#!/usr/bin/env python3
"""Run a deployed migration or one-time settings task and check its exit code."""
import json
import subprocess
import sys

if len(sys.argv) != 2 or sys.argv[1] not in {"migration", "seed"}:
    raise SystemExit("Usage: aws-run-event-task.py migration|seed")
kind = sys.argv[1]


def call(args, **kwargs):
    return subprocess.run(args, check=True, text=True, **kwargs)


identity = json.loads(call(["aws", "sts", "get-caller-identity", "--output", "json"], capture_output=True).stdout)
if identity["Account"] != "089496390808":
    raise SystemExit("Wrong AWS account; task not started.")
cluster = "bigbang-event"
base = ["aws", "ecs", "--region", "eu-west-3"]
service = json.loads(call(base + ["describe-services", "--cluster", cluster, "--services", "bigbang-event", "--output", "json"], capture_output=True).stdout)
if len(service.get("services", [])) != 1 or service["services"][0]["status"] != "ACTIVE":
    raise SystemExit("The event ECS service is unavailable; task not started.")
network = service["services"][0]["networkConfiguration"]
definition = f"bigbang-event-{kind}"
result = json.loads(call(base + ["run-task", "--cluster", cluster, "--task-definition", definition, "--launch-type", "FARGATE", "--network-configuration", json.dumps(network), "--output", "json"], capture_output=True).stdout)
if result.get("failures") or len(result.get("tasks", [])) != 1:
    raise SystemExit(f"Task could not start: {result.get('failures')}")
arn = result["tasks"][0]["taskArn"]
print(f"Started {kind} task: {arn}", flush=True)
call(base + ["wait", "tasks-stopped", "--cluster", cluster, "--tasks", arn])
result = json.loads(call(base + ["describe-tasks", "--cluster", cluster, "--tasks", arn, "--output", "json"], capture_output=True).stdout)
task = result["tasks"][0]
containers = task.get("containers", [])
if len(containers) != 1 or containers[0].get("exitCode") != 0:
    raise SystemExit(f"{kind} failed: {task.get('stoppedReason')}; containers: {containers}. Check CloudWatch /ecs/bigbang-event.")
print(f"{kind.capitalize()} completed successfully.")
