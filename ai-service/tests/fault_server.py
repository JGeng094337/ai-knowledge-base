"""阶段3专用故障注入服务；不会被生产 FastAPI 应用导入。"""

import asyncio
import json
import os

from fastapi import FastAPI
from fastapi.responses import JSONResponse, StreamingResponse


app = FastAPI(title="Stage 3 Fault Server")


def _sse(payload: dict | str) -> str:
    data = payload if isinstance(payload, str) else json.dumps(payload, ensure_ascii=False)
    return f"data: {data}\n\n"


@app.post("/agent/chat")
async def agent_chat(request: dict):
    mode = os.getenv("FAULT_MODE", "ok")
    if mode == "slow":
        await asyncio.sleep(2)
    if mode == "bad-request":
        return JSONResponse(
            status_code=400,
            content={
                "error": True,
                "code": "DOCUMENT_INPUT_ERROR",
                "message": "测试输入错误",
                "detail": "测试输入错误",
            },
        )
    if mode == "llm":
        return JSONResponse(
            status_code=502,
            content={
                "error": True,
                "code": "LLM_API_ERROR",
                "message": "测试LLM错误",
                "detail": "测试LLM错误",
            },
        )
    if mode == "vector":
        return JSONResponse(
            status_code=503,
            content={
                "error": True,
                "code": "VECTOR_STORE_ERROR",
                "message": "测试向量库错误",
                "detail": "测试向量库错误",
            },
        )
    if mode == "mysql-rollback":
        return {
            "answer": "stage3-assistant-rollback-probe",
            "model": "fault-server",
            "source": "llm",
            "references": [],
            "timestamp": "2026-08-22T00:00:00Z",
        }
    if mode == "inspect-history":
        return {
            "answer": f"history-count:{len(request.get('messages', []))}",
            "model": "fault-server",
            "source": "llm",
            "references": [],
            "timestamp": "2026-08-22T00:00:00Z",
        }
    return {
        "answer": "ok",
        "model": "fault-server",
        "source": "llm",
        "references": [],
        "timestamp": "2026-08-22T00:00:00Z",
    }


@app.post("/agent/chat/stream")
def chat_stream() -> StreamingResponse:
    mode = os.getenv("FAULT_MODE", "stream-ok")

    def frames():
        yield _sse(
            {
                "type": "metadata",
                "model": "fault-server",
                "source": "llm",
                "references": [],
            }
        )
        yield _sse({"type": "token", "token": "partial"})
        if mode == "stream-error":
            yield _sse(
                {
                    "type": "error",
                    "code": "AI_STREAM_ERROR",
                    "message": "stream failed",
                }
            )
            return
        if mode == "stream-eof":
            return
        yield _sse("[DONE]")

    return StreamingResponse(frames(), media_type="text/event-stream")
