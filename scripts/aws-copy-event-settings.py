#!/usr/bin/env python3
"""Package only the current quiz and prize configuration for a new event DB.

The temporary image is private in ECR. Never run its seed task on an existing
event database: the SQL refuses to run if a quiz or prizes already exist.
"""
import json
import os
from pathlib import Path
import subprocess
import tempfile

ACCOUNT = "089496390808"
REGION = "eu-west-3"
REGISTRY = f"{ACCOUNT}.dkr.ecr.{REGION}.amazonaws.com"


def run(args, **kwargs):
    return subprocess.run(args, check=True, **kwargs)


def query(sql):
    command = 'psql -X -A -t -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "$1"'
    result = run(["docker", "exec", "bing-bang-platform-postgres-1", "sh", "-c", command, "sh", sql], capture_output=True, text=True)
    return json.loads(result.stdout)


def literal(value):
    if value is None:
        return "NULL"
    if isinstance(value, bool):
        return "TRUE" if value else "FALSE"
    return "'" + str(value).replace("'", "''") + "'"


def insert(table, columns, row):
    return f"INSERT INTO {table} ({', '.join(columns)}) VALUES ({', '.join(literal(row[column]) for column in columns)});"


identity = json.loads(run(["aws", "sts", "get-caller-identity", "--output", "json"], capture_output=True, text=True).stdout)
if identity["Account"] != ACCOUNT:
    raise SystemExit("Wrong AWS account; no configuration was copied.")

session = query("SELECT COALESCE(json_agg(t), '[]'::json) FROM (SELECT id,title FROM quiz_sessions WHERE archived_at IS NULL) t")
if len(session) != 1:
    raise SystemExit("Expected exactly one current local quiz; nothing copied.")
questions = query("SELECT COALESCE(json_agg(t), '[]'::json) FROM (SELECT q.id,q.quiz_session_id,q.question_text,q.position,q.duration_seconds,q.points FROM quiz_questions q JOIN quiz_sessions s ON s.id=q.quiz_session_id WHERE s.archived_at IS NULL ORDER BY q.position) t")
options = query("SELECT COALESCE(json_agg(t), '[]'::json) FROM (SELECT o.id,o.question_id,o.option_text,o.position,o.correct FROM quiz_options o JOIN quiz_questions q ON q.id=o.question_id JOIN quiz_sessions s ON s.id=q.quiz_session_id WHERE s.archived_at IS NULL ORDER BY q.position,o.position) t")
prizes = query("SELECT COALESCE(json_agg(t), '[]'::json) FROM (SELECT id,name,description,category,base_weight::text,initial_stock,enabled FROM prizes ORDER BY name) t")
wheel = query("SELECT COALESCE(json_agg(t), '[]'::json) FROM (SELECT geometric_growth_factor::text,maximum_premium_multiplier::text FROM wheel_configuration WHERE id=1) t")
if not questions or not options or not prizes or len(wheel) != 1:
    raise SystemExit("Quiz or prize settings are missing; nothing copied.")

sql = ["BEGIN;", "DO $$ BEGIN IF EXISTS (SELECT 1 FROM quiz_sessions) OR EXISTS (SELECT 1 FROM prizes) THEN RAISE EXCEPTION 'Seed requires an empty quiz and prize database'; END IF; END $$;"]
sql.append(f"INSERT INTO quiz_sessions (id,title,status,created_at,updated_at,version) VALUES ({literal(session[0]['id'])},{literal(session[0]['title'])},'DRAFT',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,0);")
for row in questions:
    cols = ["id", "quiz_session_id", "question_text", "position", "duration_seconds", "points"]
    sql.append(f"INSERT INTO quiz_questions ({', '.join(cols)},created_at,updated_at) VALUES ({', '.join(literal(row[c]) for c in cols)},CURRENT_TIMESTAMP,CURRENT_TIMESTAMP);")
for row in options:
    sql.append(insert("quiz_options", ["id", "question_id", "option_text", "position", "correct"], row))
for row in prizes:
    row["remaining_stock"] = row["initial_stock"]
    sql.append(insert("prizes", ["id", "name", "description", "category", "base_weight", "initial_stock", "remaining_stock", "enabled"], row))
sql.append(f"UPDATE wheel_configuration SET geometric_growth_factor={literal(wheel[0]['geometric_growth_factor'])}, maximum_premium_multiplier={literal(wheel[0]['maximum_premium_multiplier'])}, consecutive_standard_awards=0 WHERE id=1;")
sql.append("COMMIT;")

with tempfile.TemporaryDirectory(prefix="bigbang-seed-") as folder:
    path = Path(folder)
    (path / "seed.sql").write_text("\n".join(sql) + "\n", encoding="utf-8")
    (path / "Dockerfile").write_text("FROM postgres:16-alpine\nCOPY seed.sql /seed.sql\n", encoding="utf-8")
    run(["docker", "build", "-t", "bigbang-event-seed:local", folder])
    token = run(["aws", "ecr", "get-login-password", "--region", REGION], capture_output=True, text=True).stdout
    with tempfile.TemporaryDirectory(prefix="bigbang-docker-") as config:
        env = {**os.environ, "DOCKER_CONFIG": config}
        run(["docker", "login", "--username", "AWS", "--password-stdin", REGISTRY], input=token, text=True, env=env, stdout=subprocess.DEVNULL)
        del token
        target = f"{REGISTRY}/bigbang-event/flyway:seed"
        run(["docker", "tag", "bigbang-event-seed:local", target], env=env)
        run(["docker", "push", target], env=env)
print(f"Prepared settings: {len(questions)} questions and {len(prizes)} prizes; no participants or history.")
