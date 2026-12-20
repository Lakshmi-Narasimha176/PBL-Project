"""Run procurement integration tests with a new MySQL container and live FastAPI."""
from datetime import datetime, timezone
import base64
import argparse
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import sys
import tempfile
import time
import uuid

import httpx

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ai-service"))
from app.services import news


def executable(name, fallback=None):
    path = shutil.which(name) or (str(fallback) if fallback and fallback.is_file() else None)
    if not path:
        raise RuntimeError(f"{name} is required.")
    return path


def run(command, env=None, cwd=None):
    if os.name == "nt" and str(command[0]).lower().endswith((".cmd", ".bat")):
        command = subprocess.list2cmdline(command)
    return subprocess.run(command, env=env, cwd=cwd, capture_output=True, text=True,
                          shell=isinstance(command, str), check=True).stdout.strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--focused", action="store_true",
                        help="run only the opportunity and Flyway integration tests")
    focused = parser.parse_args().focused
    fallback = Path.home() / "AppData/Local/Programs/DockerDesktop/resources/bin/docker.exe"
    docker = executable("docker", fallback)
    maven = executable("mvn")
    password = secrets.token_urlsafe(24)
    env = os.environ | {"MYSQL_ROOT_PASSWORD": password, "MYSQL_DATABASE": "smartstock_test"}
    name = "smartstock-procurement-test-" + uuid.uuid4().hex
    container = None
    service = None
    flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0
    try:
        container = run([docker, "run", "--detach", "--rm", "--name", name, "-p", "127.0.0.1::3306",
                         "-e", "MYSQL_ROOT_PASSWORD", "-e", "MYSQL_DATABASE", "mysql:8.0.46"], env=env)
        port = run([docker, "port", container, "3306/tcp"]).rsplit(":", 1)[1]
        deadline = time.monotonic() + 150
        while time.monotonic() < deadline:
            try:
                run([docker, "exec", "-e", "MYSQL_PWD", container, "mysql", "-h", "127.0.0.1",
                     "-u", "root", "smartstock_test", "-e", "SELECT 1"],
                    env=os.environ | {"MYSQL_PWD": password})
                break
            except subprocess.CalledProcessError:
                time.sleep(2)
        else:
            raise RuntimeError("Disposable MySQL did not become ready.")
        run([docker, "exec", "-e", "MYSQL_PWD", container, "mysql", "-u", "root",
             "-e", "CREATE DATABASE smartstock_v23"], env=os.environ | {"MYSQL_PWD": password})
        print("Disposable MySQL 8.0.46 is ready.", flush=True)
        with tempfile.TemporaryDirectory() as tmp:
            os.environ["NEWS_DATABASE_PATH"] = str(Path(tmp) / "news.sqlite")
            at = datetime.now(timezone.utc).isoformat()
            news.store_articles([dict(headline="Karnataka onion crop shortage", url="https://example.org/onion",
                                      source="PIB", published_at=at, retrieved_at=at,
                                      category="shortage", region="Karnataka")])
            with socket.socket() as listener:
                listener.bind(("127.0.0.1", 0))
                ai_port = listener.getsockname()[1]
            ai_url = f"http://127.0.0.1:{ai_port}"
            test_env = os.environ | {"NEWS_COLLECTION_ENABLED": "false", "SMARTSTOCK_MYSQL_INTEGRATION": "true",
                                     "SMARTSTOCK_AI_LIVE_INTEGRATION": "true",
                                     "SMARTSTOCK_TEST_DB_HOST": "127.0.0.1", "SMARTSTOCK_TEST_DB_PORT": port,
                                     "SMARTSTOCK_TEST_DB_USERNAME": "root",
                                     "SMARTSTOCK_TEST_DB_PASSWORD": password, "SMARTSTOCK_TEST_AI_URL": ai_url,
                                     "SMARTSTOCK_JWT_SECRET": base64.b64encode(secrets.token_bytes(32)).decode(),
                                     "INVOICE_ENCRYPTION_KEY": base64.b64encode(secrets.token_bytes(32)).decode()}
            service = subprocess.Popen([sys.executable, "-m", "uvicorn", "app.main:app", "--host", "127.0.0.1",
                                        "--port", str(ai_port)], cwd=ROOT / "ai-service", env=test_env,
                                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, creationflags=flags)
            try:
                for _ in range(150):
                    if service.poll() is not None:
                        raise RuntimeError("FastAPI exited before readiness.")
                    try:
                        if httpx.get(ai_url + "/health", timeout=1).status_code == 200:
                            break
                    except httpx.TransportError:
                        pass
                    time.sleep(0.2)
                else:
                    raise RuntimeError("FastAPI readiness timed out.")
                print("Live FastAPI is ready.", flush=True)
                selections = ["-Dtest=ProcurementOpportunityMySqlIntegrationTest,FlywayMySqlIntegrationTest"]
                if not focused:
                    selections.append(None)
                for selection in selections:
                    command = [maven, "-q"] + ([selection] if selection else []) + ["test"]
                    print("Running " + (selection or "complete backend suite"), flush=True)
                    try:
                        run(command, env=test_env, cwd=ROOT / "backend")
                    except subprocess.CalledProcessError as error:
                        print((error.stdout or "")[-18000:], file=sys.stderr)
                        raise
            finally:
                service.terminate()
                service.wait(timeout=15)
                service = None
    finally:
        if service is not None and service.poll() is None:
            service.terminate()
            service.wait(timeout=15)
        if container:
            run([docker, "stop", container])
            print("Stopped the disposable MySQL container.", flush=True)


if __name__ == "__main__":
    main()
