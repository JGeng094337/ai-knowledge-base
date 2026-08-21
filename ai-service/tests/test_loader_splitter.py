import pytest

from app.exceptions import DocumentInputException
from app.rag.loader import load_document
from app.rag.splitter import split_text


def test_invalid_utf8_is_rejected(tmp_path):
    path = tmp_path / "bad.txt"
    path.write_bytes(b"valid\xffbroken")

    with pytest.raises(DocumentInputException, match="UTF-8"):
        load_document(str(path))


def test_splitter_does_not_add_fully_redundant_tail():
    text = "a" * 450

    chunks = split_text(text)

    assert [len(chunk) for chunk in chunks] == [450]


def test_splitter_keeps_overlap_when_new_content_remains():
    text = "a" * 501

    chunks = split_text(text)

    assert [len(chunk) for chunk in chunks] == [500, 101]
    assert chunks[0][-100:] == chunks[1][:100]
