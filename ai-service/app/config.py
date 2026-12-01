import os


SERVICE_HOST = os.getenv("AI_SERVICE_HOST", "127.0.0.1")
SERVICE_PORT = int(os.getenv("AI_SERVICE_PORT", "8000"))
LOG_LEVEL = os.getenv("LOG_LEVEL", "info")
