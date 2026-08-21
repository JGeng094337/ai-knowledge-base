"""
文档加载模块。

支持 .txt、.md、.pdf 三类文件，把不同格式统一转成纯文本。
"""

from pathlib import Path

from app.exceptions import DocumentProcessException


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
        raise DocumentProcessException(f"文件不存在：{file_path}")
    if not path.is_file():
        raise DocumentProcessException(f"路径不是文件：{file_path}")

    suffix = path.suffix.lower()
    if suffix in {".txt", ".md", ".markdown"}:
        return path.read_text(encoding="utf-8", errors="ignore")        # read_text：按照路径直接提取文件文本并返回一个字符串
    if suffix == ".pdf":
        return _load_pdf(path)
    raise DocumentProcessException(f"暂不支持的文件格式：{suffix}")


def _load_pdf(path: Path) -> str:
    """使用 pypdf 提取 PDF 文本。"""

    try:
        from pypdf import PdfReader
    except ImportError as exc:
        raise DocumentProcessException("缺少 pypdf 依赖，请先执行 pip install -r requirements.txt") from exc

    try:
        reader = PdfReader(str(path))
        pages = [page.extract_text() or "" for page in reader.pages]
        return "\n".join(pages).strip()
    except Exception as exc:
        raise DocumentProcessException(f"PDF 解析失败：{exc}") from exc

