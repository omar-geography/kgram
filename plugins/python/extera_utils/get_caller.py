# kgram: caller inspection helper compatible with exteraGram SDK (exteraSquad, GPL-3.0-or-later).
import inspect
import os
from typing import Optional


def get_caller_file(depth: int = 2) -> Optional[str]:
    frame = inspect.currentframe()
    try:
        for _ in range(max(1, int(depth))):
            if frame is None:
                return None
            frame = frame.f_back
        if frame is None:
            return None
        return frame.f_code.co_filename
    finally:
        del frame


def get_caller_name(depth: int = 2) -> Optional[str]:
    path = get_caller_file(depth + 1)
    if not path:
        return None
    return os.path.splitext(os.path.basename(path))[0]


__all__ = ["get_caller_file", "get_caller_name"]
