"""Run live React and JavaFX market/festival workflows on isolated local services."""

from __future__ import annotations

import base64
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


def free_port() -> int:
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return int(sock.getsockname()[1])


def wait_http(url: str, process: subprocess.Popen, log: Path, timeout: int = 180) -> None:
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"Service exited early; see {log}\n{log.read_text(errors='replace')[-12000:]}")
        try:
            if httpx.get(url, timeout=1).status_code == 200:
                return
        except httpx.TransportError:
            pass
        time.sleep(0.25)
    raise RuntimeError(f"Timed out waiting for {url}; see {log}\n{log.read_text(errors='replace')[-12000:]}")


def main() -> int:
    docker = shutil.which("docker")
    maven = shutil.which("mvn")
    npm = shutil.which("npm")
    if not all((docker, maven, npm)):
        raise RuntimeError("Docker, Maven and npm are required.")
    api_port = 8080
    with socket.socket() as listener:
        try:
            listener.bind(("127.0.0.1", api_port))
        except OSError as error:
            raise RuntimeError("Port 8080 is occupied; refusing to use a possibly non-test service.") from error

    container = f"smartstock-ui-live-{uuid.uuid4().hex[:12]}"
    mysql_password = secrets.token_urlsafe(24)
    mysql_env = os.environ | {"MYSQL_ROOT_PASSWORD": mysql_password, "MYSQL_DATABASE": "smartstock"}
    run = subprocess.run
    run([docker, "run", "--detach", "--rm", "--name", container, "-p", "127.0.0.1::3306",
         "-e", "MYSQL_ROOT_PASSWORD", "-e", "MYSQL_DATABASE", "mysql:8.0.46"], env=mysql_env,
        check=True, capture_output=True, text=True)
    processes: list[subprocess.Popen] = []
    log_handles = []
    with tempfile.TemporaryDirectory(prefix="smartstock-ui-live-") as temp:
        log_dir = Path(temp)
        try:
            port_result = run([docker, "port", container, "3306/tcp"], check=True, capture_output=True, text=True)
            mysql_port = int(port_result.stdout.strip().rsplit(":", 1)[1])
            deadline = time.monotonic() + 150
            while time.monotonic() < deadline:
                ready = run([docker, "exec", "-e", "MYSQL_PWD", container, "mysql", "-h", "127.0.0.1",
                             "-u", "root", "smartstock", "-e", "SELECT 1"], env=os.environ | {"MYSQL_PWD": mysql_password},
                            capture_output=True, text=True)
                if ready.returncode == 0:
                    break
                time.sleep(2)
            else:
                raise RuntimeError("Disposable MySQL did not become ready.")

            ai_port = free_port()
            ai_url = f"http://127.0.0.1:{ai_port}"
            service_token = secrets.token_urlsafe(32)
            ai_env = os.environ | {"NEWS_COLLECTION_ENABLED": "false", "AI_SERVICE_TOKEN": service_token}
            ai_log = (log_dir / "ai.log").open("w", encoding="utf-8")
            log_handles.append(ai_log)
            processes.append(subprocess.Popen([sys.executable, "-m", "uvicorn", "app.main:app", "--host",
                                               "127.0.0.1", "--port", str(ai_port)], cwd=ROOT / "ai-service",
                                              env=ai_env, stdout=ai_log, stderr=subprocess.STDOUT))
            wait_http(ai_url + "/health", processes[-1], log_dir / "ai.log")
            internal_check = httpx.get(ai_url + "/api/v1/ai/status",
                                       headers={"Authorization": f"Bearer {service_token}"}, timeout=5)
            if internal_check.status_code != 200:
                raise RuntimeError(f"FastAPI rejected the configured internal token (HTTP {internal_check.status_code}).")

            jwt_secret = base64.b64encode(secrets.token_bytes(32)).decode()
            backend_env = os.environ | {
                "SERVER_PORT": str(api_port),
                "DB_URL": f"jdbc:mysql://127.0.0.1:{mysql_port}/smartstock?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC",
                "DB_USERNAME": "root", "DB_PASSWORD": mysql_password,
                "SMARTSTOCK_JWT_SECRET": jwt_secret, "AI_SERVICE_URL": ai_url,
                "AI_SERVICE_TOKEN": service_token,
                "NEWS_COLLECTION_ENABLED": "false", "SMARTSTOCK_FESTIVALS_REFRESH_CRON": "0 0 0 1 1 *",
                "SMARTSTOCK_AI_PROCUREMENT_REFRESH_CRON": "0 0 0 1 1 *",
                "SMARTSTOCK_MARKET_AGMARKNET_REFRESH_CRON": "0 0 0 1 1 *",
            }
            backend_log = (log_dir / "backend.log").open("w", encoding="utf-8")
            log_handles.append(backend_log)
            processes.append(subprocess.Popen([maven, "spring-boot:run", "-q"], cwd=ROOT / "backend",
                                              env=backend_env, stdout=backend_log, stderr=subprocess.STDOUT))
            api_url = f"http://127.0.0.1:{api_port}"
            wait_http(api_url + "/api/v1/health", processes[-1], log_dir / "backend.log")

            live_env = os.environ | {"SMARTSTOCK_LIVE_E2E": "true", "SMARTSTOCK_API_URL": api_url}
            print("Running live JavaFX festival and market journey…", flush=True)
            run([maven, "-q", "-Dtest=FestivalMarketLiveE2ETest", "test"], cwd=ROOT / "desktop",
                env=live_env, check=True)
            print("JavaFX live festival and market journey passed.", flush=True)

            print("Running live React market/festival journey…", flush=True)
            react_env = live_env | {"SMARTSTOCK_E2E_PORT": "4174"}
            run([npm, "run", "e2e", "--", "--grep", "@live React shows persisted festival analysis and market history",
                 "--reporter=list"], cwd=ROOT / "frontend",
                env=react_env, check=True)
            print("React live journeys passed.", flush=True)
            return 0
        except Exception:
            for path in (log_dir / "ai.log", log_dir / "backend.log"):
                if path.is_file():
                    try:
                        lines = path.read_text(errors="replace").splitlines()
                        selected = [line for line in lines if any(mark in line.lower() for mark in
                                    ("error", "warn", "403", "401", "authentication", "rejected"))]
                        if selected:
                            print(f"Diagnostic lines from {path.name}:", file=sys.stderr)
                            print("\n".join(selected[-60:]), file=sys.stderr)
                    except OSError:
                        pass
            raise
        finally:
            for process in reversed(processes):
                if process.poll() is None:
                    if os.name == "nt":
                        run(["taskkill", "/PID", str(process.pid), "/T", "/F"],
                            check=False, capture_output=True, text=True)
                    else:
                        process.terminate()
                    try:
                        process.wait(timeout=15)
                    except subprocess.TimeoutExpired:
                        process.kill()
            for handle in log_handles:
                handle.close()
            run([docker, "stop", container], check=False, capture_output=True, text=True)


if __name__ == "__main__":
    raise SystemExit(main())
