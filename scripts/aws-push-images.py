#!/usr/bin/env python3
"""Push prebuilt event images without writing ECR credentials to the user's Docker config."""
import argparse
import json
import os
import subprocess
import tempfile

ACCOUNT = "089496390808"
REGION = "eu-west-3"
REGISTRY = f"{ACCOUNT}.dkr.ecr.{REGION}.amazonaws.com"
IMAGES = {"backend": "bigbang-backend-aws:local", "frontend": "bigbang-frontend-aws:local", "flyway": "bigbang-flyway-aws:local"}

parser = argparse.ArgumentParser()
parser.add_argument("--image", choices=IMAGES, help="Push only this image")
parser.add_argument("--tag", default="event", help="Immutable release tag")
args = parser.parse_args()


def run(args, **kwargs):
    return subprocess.run(args, check=True, **kwargs)


identity = json.loads(run(["aws", "sts", "get-caller-identity", "--output", "json"], capture_output=True, text=True).stdout)
if identity["Account"] != ACCOUNT:
    raise SystemExit("Wrong AWS account; no images were pushed.")
token = run(["aws", "ecr", "get-login-password", "--region", REGION], capture_output=True, text=True).stdout
with tempfile.TemporaryDirectory(prefix="bigbang-docker-") as config:
    env = {**os.environ, "DOCKER_CONFIG": config}
    run(["docker", "login", "--username", "AWS", "--password-stdin", REGISTRY], input=token, text=True, env=env, stdout=subprocess.DEVNULL)
    del token
    for name, source in IMAGES.items():
        if args.image and args.image != name:
            continue
        target = f"{REGISTRY}/bigbang-event/{name}:{args.tag}"
        run(["docker", "tag", source, target], env=env)
        run(["docker", "push", target], env=env)
