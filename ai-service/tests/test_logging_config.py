import subprocess
import sys
from pathlib import Path


def test_importing_main_enables_application_info_logs() -> None:
    ai_service_root = Path(__file__).resolve().parents[1]
    probe = """
import logging
import app.main

app_logger = logging.getLogger("app")
print(logging.getLevelName(app_logger.getEffectiveLevel()))
print(any(isinstance(handler, logging.StreamHandler) for handler in app_logger.handlers))
"""

    completed = subprocess.run(
        [sys.executable, "-c", probe],
        cwd=ai_service_root,
        check=True,
        capture_output=True,
        text=True,
    )

    assert completed.stdout.splitlines() == ["INFO", "True"]
