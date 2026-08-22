"""阶段3专用故障注入服务；不会被生产 FastAPI 应用导入。"""

import asyncio
import os

from fastapi import FastAPI
from fastapi.responses import JSONResponse


app = FastAPI(title="Stage 3 Fault Server")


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
