#!/usr/bin/env python3
"""Delete one event participant who has no quiz, draw, or prize history."""
import argparse
import json
import subprocess

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("number", type=int, help="Participant number, for example 62")
args = parser.parse_args()
if args.number < 1 or args.number > 2147483647:
    parser.error("participant number must be a positive 32-bit integer")


def call(command):
    result = subprocess.run(command, capture_output=True, text=True, check=True)
    return json.loads(result.stdout)


account = call(["aws", "sts", "get-caller-identity", "--output", "json"])["Account"]
if account != "089496390808":
    raise SystemExit("Wrong AWS account; no participant was deleted.")
base = ["aws", "ecs", "--region", "eu-west-3"]
cluster = "bigbang-event"
service = call(base + ["describe-services", "--cluster", cluster, "--services", cluster, "--output", "json"])["services"][0]
n = args.number
sql = f"""BEGIN;
SELECT pg_advisory_xact_lock(612047222);
SELECT id FROM draw_control WHERE id=1 FOR UPDATE;
SELECT pg_advisory_xact_lock(612047221);
SELECT id FROM quiz_sessions WHERE archived_at IS NULL FOR UPDATE;
SELECT id FROM participants WHERE participant_number={n} FOR UPDATE;
DO $$ BEGIN
IF NOT EXISTS (SELECT 1 FROM participants WHERE participant_number={n}) THEN RAISE EXCEPTION 'Participant not found'; END IF;
IF EXISTS (SELECT 1 FROM quiz_sessions WHERE archived_at IS NULL AND status NOT IN ('DRAFT','FINISHED')) THEN RAISE EXCEPTION 'Quiz is active'; END IF;
IF EXISTS (SELECT 1 FROM quiz_answers a JOIN participants p ON p.id=a.participant_id WHERE p.participant_number={n}) OR EXISTS (SELECT 1 FROM draws d JOIN participants p ON p.id=d.participant_id WHERE p.participant_number={n}) OR EXISTS (SELECT 1 FROM prize_awards a JOIN participants p ON p.id=a.participant_id WHERE p.participant_number={n}) THEN RAISE EXCEPTION 'Participant has linked quiz, draw or prize history'; END IF;
END $$;
DELETE FROM spring_session WHERE principal_name IN (SELECT id::text FROM participants WHERE participant_number={n}) AND principal_name NOT IN (SELECT username FROM administrator_accounts);
DELETE FROM participant_registration_sessions WHERE participant_id IN (SELECT id FROM participants WHERE participant_number={n});
DELETE FROM participants WHERE participant_number={n};
COMMIT;
SELECT json_build_object('remaining',(SELECT count(*) FROM participants WHERE participant_number={n}));"""
overrides = {"containerOverrides": [{"name": "seed", "command": ["psql", "-X", "-A", "-t", "-v", "ON_ERROR_STOP=1", "-c", sql]}]}
result = call(base + ["run-task", "--cluster", cluster, "--task-definition", "bigbang-event-seed", "--launch-type", "FARGATE", "--network-configuration", json.dumps(service["networkConfiguration"]), "--overrides", json.dumps(overrides), "--output", "json"])
if result["failures"] or len(result["tasks"]) != 1:
    raise SystemExit("Unable to start the database task; no participant was deleted.")
arn = result["tasks"][0]["taskArn"]
print(f"Checking participant #{n:03d}...", flush=True)
subprocess.run(base + ["wait", "tasks-stopped", "--cluster", cluster, "--tasks", arn], check=True)
task = call(base + ["describe-tasks", "--cluster", cluster, "--tasks", arn, "--output", "json"])["tasks"][0]
logs = call(["aws", "logs", "get-log-events", "--region", "eu-west-3", "--log-group-name", "/ecs/bigbang-event", "--log-stream-name", "event/seed/" + arn.rsplit("/", 1)[1], "--start-from-head", "--output", "json"])
messages = [event["message"] for event in logs["events"]]
if task["containers"][0].get("exitCode") != 0:
    details = next((m for m in messages if "ERROR:" in m), "See CloudWatch logs for details.")
    raise SystemExit(f"No participant was deleted: {details}")
if not any('"remaining" : 0' in message for message in messages):
    raise SystemExit("Task succeeded, but the deletion could not be verified; check CloudWatch logs.")
print(f"Deleted participant #{n:03d}. Refresh the admin page to see the change.")
