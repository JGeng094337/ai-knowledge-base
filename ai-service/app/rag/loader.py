"""
文档加载模块。

支持 .txt、.md、.pdf 三类文件，把不同格式统一转成纯文本。
"""

from pathlib import Path

from app.exceptions import DocumentInputException


def load_document(file_path: str) -> str:
    """
    加载文档并返回纯文本。

    参数：
    - file_path：本地文件路径。

    返回：
    - str：文档中的纯文本内容。
    """

    path = Path(file_path)
    if not path.exists():
        raise DocumentInputException(f"文件不存在：{path.name}")
    if not path.is_file():
        raise DocumentInputException(f"路径不是文件：{path.name}")

    suffix = path.suffix.lower()
    if suffix in {".txt", ".md", ".markdown"}:
        try:
            return path.read_text(encoding="utf-8")
        except UnicodeDecodeError as exc:
            raise DocumentInputException(
                f"文件 {path.name} 不是有效的 UTF-8 文本"
            ) from exc
    if suffix == ".pdf":
        return _load_pdf(path)
    raise DocumentInputException(f"暂不支持的文件格式：{suffix}")


def _load_pdf(path: Path) -> str:
    """使用 pypdf 提取 PDF 文本。"""

    try:
        from pypdf import PdfReader
    except ImportError as exc:
        raise DocumentInputException("缺少 PDF 解析依赖，请联系服务管理员") from exc

    try:
        reader = PdfReader(str(path))
        pages = [page.extract_text() or "" for page in reader.pages]
        return "\n".join(pages).strip()
    except Exception as exc:
        raise DocumentInputException(f"PDF 文件 {path.name} 解析失败") from exc
