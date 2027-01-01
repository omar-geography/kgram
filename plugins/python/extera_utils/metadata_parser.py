# kgram: metadata parser helper compatible with exteraGram SDK (exteraSquad, GPL-3.0-or-later).
import ast
from typing import Any, Dict

META_KEYS = (
    "__id__",
    "__name__",
    "__description__",
    "__author__",
    "__version__",
    "__icon__",
    "__min_version__",
    "__requirements__",
    "__sdk_version__",
)


def parse_metadata_source(source: str, filename: str = "<plugin>") -> Dict[str, Any]:
    """Parse plugin metadata assignments safely without executing plugin code."""
    meta: Dict[str, Any] = {}
    tree = ast.parse(source, filename)
    for node in tree.body:
        if isinstance(node, ast.AnnAssign):
            target = node.target
            value = node.value
        elif isinstance(node, ast.Assign) and len(node.targets) == 1:
            target = node.targets[0]
            value = node.value
        else:
            continue
        if isinstance(target, ast.Name) and target.id in META_KEYS and value is not None:
            try:
                meta[target.id.strip("_")] = ast.literal_eval(value)
            except Exception:
                pass
    return meta


def parse_metadata_file(path: str) -> Dict[str, Any]:
    with open(path, encoding="utf-8-sig") as f:
        return parse_metadata_source(f.read(), path)


__all__ = ["META_KEYS", "parse_metadata_source", "parse_metadata_file"]
