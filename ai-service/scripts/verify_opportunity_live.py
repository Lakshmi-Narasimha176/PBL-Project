"""Run the Java AI client against an isolated, live FastAPI fixture."""
from datetime import datetime, timezone
import os
from pathlib import Path
import shutil
import socket
import subprocess
import sys
import tempfile
import time

import httpx

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app.services import news


def main():
    maven = shutil.which("mvn")
    if not maven:
        raise SystemExit("Maven must be available on PATH.")
    root = Path(__file__).resolve().parents[2]
    with tempfile.TemporaryDirectory() as tmp:
        os.environ["NEWS_DATABASE_PATH"] = str(Path(tmp) / "news.sqlite")
        now = datetime.now(timezone.utc).isoformat()
        news.store_articles([dict(headline="Karnataka onion crop shortage", url="https://example.org/onion",
                                  source="PIB", published_at=now, retrieved_at=now,
                                  category="shortage", region="Karnataka")])
        with socket.socket() as listener:
            listener.bind(("127.0.0.1", 0))
            port = listener.getsockname()[1]
        env = os.environ | {"NEWS_COLLECTION_ENABLED": "false", "SMARTSTOCK_LIVE_AI_URL": f"http://127.0.0.1:{port}"}
        flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0
        service = subprocess.Popen([sys.executable, "-m", "uvicorn", "app.main:app", "--host", "127.0.0.1",
                                    "--port", str(port)], cwd=root / "ai-service", env=env,
                                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, creationflags=flags)
        try:
            deadline = time.monotonic() + 45
            while time.monotonic() < deadline:
                if service.poll() is not None:
                    raise RuntimeError("AI service exited before readiness.")
                try:
                    if httpx.get(env["SMARTSTOCK_LIVE_AI_URL"] + "/health", timeout=1).status_code == 200:
                        break
                except httpx.TransportError:
                    pass
                time.sleep(0.2)
            else:
                raise RuntimeError("AI service readiness timed out.")
            command = [maven, "-q", "-Dtest=AiOpportunityLiveIT", "test"]
            if os.name == "nt":
                command = subprocess.list2cmdline(command)
            return subprocess.run(command, cwd=root / "backend", env=env, shell=os.name == "nt").returncode
        finally:
            service.terminate()
            try:
                service.wait(timeout=10)
            except subprocess.TimeoutExpired:
                service.kill()
                service.wait(timeout=10)


if __name__ == "__main__":
    sys.exit(main())
