"""Luminous backend entrypoint."""
from __future__ import annotations

import logging
import time
import uuid

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse

from app import __version__
from app.api.routes import router
from app.config import get_settings
from app.observability import configure_logging, log_event

configure_logging()
log = logging.getLogger("luminous.main")
settings = get_settings()

app = FastAPI(title=settings.app_name, version=__version__)
app.add_middleware(
    CORSMiddleware,
    allow_origins=[o.strip() for o in settings.cors_origins.split(",")],
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)
app.include_router(router)


@app.middleware("http")
async def request_logging(request: Request, call_next):
    request_id = request.headers.get("x-request-id") or str(uuid.uuid4())
    start = time.perf_counter()
    status = 500
    try:
        response = await call_next(request)
        status = response.status_code
        return response
    except Exception as exc:
        log_event(
            log,
            "http_error",
            request_id=request_id,
            path=request.url.path,
            error_type=type(exc).__name__,
            error=str(exc)[:200],
        )
        return JSONResponse(
            status_code=500,
            content={"error": "Internal server error", "request_id": request_id},
        )
    finally:
        log_event(
            log,
            "http_request",
            request_id=request_id,
            method=request.method,
            path=request.url.path,
            status_code=status,
            duration_ms=int((time.perf_counter() - start) * 1000),
        )


@app.get("/")
async def root():
    return {"app": settings.app_name, "version": __version__, "docs": "/docs"}
