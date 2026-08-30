"""Application-owned logging configuration."""

import logging


def configure_application_logging() -> None:
    """Expose INFO logs from ``app.*`` without enabling noisy dependencies."""

    app_logger = logging.getLogger("app")
    app_logger.setLevel(logging.INFO)
    app_logger.propagate = False

    if not app_logger.handlers:
        handler = logging.StreamHandler()
        handler.setFormatter(
            logging.Formatter("%(asctime)s %(levelname)s %(name)s - %(message)s")
        )
        app_logger.addHandler(handler)
