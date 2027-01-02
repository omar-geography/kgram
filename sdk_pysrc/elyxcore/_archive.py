"""Read and run exteraGram's structured plugin archives in KGram's Python engine."""
from __future__ import annotations

import builtins
import importlib
from importlib.machinery import ModuleSpec, PathFinder
import json
from pathlib import Path
import re
import shutil
import stat
import sys
import tempfile
from types import ModuleType
from zipfile import ZipFile

import yaml

_METADATA = ("metainfo.yaml", "metainfo.yml", "metainfo.json")
_REFMAPS = ("refmap.yaml", "refmap.yml", "refmap.json")
_DATA_SUFFIXES = {".yaml", ".yml", ".json"}
_ID = re.compile(r"[a-zA-Z0-9_]{2,32}\Z")
_MAX_CONFIG = 256 * 1024
_MAX_BYTES = 128 * 1024 * 1024
_MAX_FILES = 4096
_PREFIX = "_kgram_elyx_"
_ACTIVE = {}


def _path(value):
    if not isinstance(value, str) or "\\" in value or "\0" in value:
        raise ValueError(f"Invalid Elyx path: {value!r}")
    if any(part in ("", ".", "..") for part in value.split("/")):
        raise ValueError(f"Invalid Elyx path: {value!r}")
    return value


def _index(archive):
    files = {}
    entries = archive.infolist()
    if len(entries) > _MAX_FILES or sum(e.file_size for e in entries) > _MAX_BYTES:
        raise ValueError("Elyx archive exceeds the extraction limit")
    for entry in entries:
        name = _path(entry.orig_filename.removesuffix("/"))
        if stat.S_ISLNK(entry.external_attr >> 16):
            raise ValueError("Elyx archive contains a symbolic link")
        if entry.flag_bits & 1:
            raise ValueError("Password-protected Elyx archives are not supported in KGram")
        if not entry.is_dir():
            if name in files:
                raise ValueError(f"Duplicate file in Elyx archive: {name}")
            files[name] = entry
    for name in files:
        if any(str(parent) in files for parent in Path(name).parents):
            raise ValueError(f"Conflicting Elyx archive path: {name}")
    return files


class _ElyxYamlLoader(yaml.SafeLoader):
    """Allow ordinary anchors/merge keys, but bound the graph before construction."""

    def compose_node(self, parent, index):
        depth = getattr(self, "_elyx_depth", 0)
        if depth >= 64:
            raise ValueError("Elyx YAML nesting limit exceeded")
        self._elyx_depth = depth + 1
        try:
            return super().compose_node(parent, index)
        finally:
            self._elyx_depth = depth

    def construct_document(self, node):
        active = set()
        remaining = 20_000

        def visit(item, depth):
            nonlocal remaining
            remaining -= 1
            if id(item) in active:
                raise ValueError("Cyclic YAML aliases in Elyx data")
            if depth >= 64 or remaining < 0:
                raise ValueError("Elyx YAML expansion limit exceeded")
            active.add(id(item))
            if isinstance(item, yaml.MappingNode):
                for key, value in item.value:
                    visit(key, depth + 1)
                    visit(value, depth + 1)
            elif isinstance(item, yaml.SequenceNode):
                for value in item.value:
                    visit(value, depth + 1)
            active.remove(id(item))

        visit(node, 0)
        return super().construct_document(node)


def _mapping(archive, files, name, optional=False):
    entry = files.get(name)
    if entry is None and optional:
        return {}
    if entry is None or entry.file_size > _MAX_CONFIG or Path(name).suffix not in _DATA_SUFFIXES:
        raise ValueError(f"Missing, oversized or unsupported Elyx data file: {name}")
    text = archive.read(entry).decode("utf-8-sig")
    if name.endswith(".json"):
        value = json.loads(text)
    else:
        try:
            value = yaml.load(text, Loader=_ElyxYamlLoader)
        except (ValueError, yaml.YAMLError) as exc:
            raise ValueError(f"Invalid YAML in Elyx data {name}: {exc}") from exc
    if value is None:
        return {}
    if not isinstance(value, dict) or not all(isinstance(key, str) for key in value):
        raise ValueError(f"Expected a string-keyed mapping in {name}")
    return value


def _read(archive):
    files = _index(archive)
    refmap = _mapping(archive, files, next((p for p in _REFMAPS if p in files), _REFMAPS[0]), optional=True)
    for key in ("metainfo", "main", "assets", "strings", "wheels"):
        if key in refmap:
            refmap[key] = _path(refmap[key].rstrip("/") if key in ("assets", "strings", "wheels") and isinstance(refmap[key], str) else refmap[key])
    metadata_path = refmap.get("metainfo") or next((p for p in _METADATA if p in files), None)
    if metadata_path is None:
        raise ValueError("Elyx archive must contain metainfo.yaml, metainfo.yml, metainfo.json, or a refmap pointing to its metadata")
    meta = {key.removeprefix("__").removesuffix("__"): value
            for key, value in _mapping(archive, files, metadata_path).items()}
    if not isinstance(meta.get("id"), str) or not _ID.fullmatch(meta["id"]):
        raise ValueError("Elyx metadata must declare a valid id (2–32 letters, digits or underscores)")
    if not isinstance(meta.get("name"), str) or not meta["name"].strip():
        raise ValueError("Elyx metadata must declare a non-empty name")
    main = refmap.get("main") or next((p for p in ("main.py", "main.pyc", "__init__.py", "__init__.pyc") if p in files), None)
    if main not in files or Path(main).suffix not in (".py", ".pyc"):
        raise ValueError("Elyx entry point is missing; check refmap's main path")
    # Report unsupported bundled-dependency packages rather than silently ignoring them.
    if "wheels" in refmap and any(name.startswith(refmap["wheels"] + "/") and name.endswith(".whl") for name in files):
        raise ValueError("Elyx archives with bundled wheel dependencies are not supported in KGram")
    return files, refmap, meta, main


def _strings(archive, files, refmap):
    location = refmap.get("strings") or next((p for p in ("strings.yaml", "strings.yml", "strings.json") if p in files), "strings")
    if location in files:
        return {"en": _mapping(archive, files, location)}
    result = {}
    for name in sorted(files):
        if name.startswith(location + "/"):
            base = name[len(location) + 1:]
            if "/" not in base and Path(base).suffix in _DATA_SUFFIXES:
                stem = Path(base).stem
                lang = stem.rsplit("_", 1)[-1] if "_" in stem else (stem if re.fullmatch(r"[a-z]{2}(?:-[A-Za-z]{2})?", stem) else "en")
                result.setdefault(lang, {}).update(_mapping(archive, files, name))
    return result


def read_metadata(file_path):
    """Return install metadata without importing or executing a plugin."""
    with ZipFile(file_path) as archive:
        files, refmap, meta, _ = _read(archive)
        loc = _strings(archive, files, refmap)
        fields = ("id", "name", "description", "version", "icon", "author", "min_version", "app_version", "sdk_version", "requirements", "category")
        props = {k: str(meta[k]).strip() for k in fields
                 if isinstance(meta.get(k), (str, int, float)) and not isinstance(meta[k], bool)}
        for key in ("requirements", "category"):
            entries = meta.get(key)
            if isinstance(entries, list) and all(isinstance(x, str) for x in entries):
                props[key] = ",".join(entries)
        if "description" in props:
            props["description"] = re.sub(r"\{(\w+)\}", lambda m: str(loc.get("en", {}).get(m[1], m[0])), props["description"])
        return props


def _state_from_stack():
    frame = sys._getframe(1)
    while frame:
        name = frame.f_globals.get("__name__", "").partition(".")[0]
        if name in _ACTIVE:
            return _ACTIVE[name]
        frame = frame.f_back
    return None


def get_environment():
    state = _state_from_stack()
    return state["environment"] if state else None


def _find_local(state, name):
    if not name or name.split(".", 1)[0] in sys.builtin_module_names:
        return None
    # These are host SDK modules and Java package roots, not plugin overrides.
    if name.split(".", 1)[0] in {"android", "androidx", "base_plugin", "client_utils", "com", "de", "elyx", "elyxcore", "hook_utils", "java", "org", "ui"}:
        return None
    top = name.partition(".")[0]
    for path in state["sources"]:
        spec = PathFinder.find_spec(top, [str(path)])
        if spec is not None:
            return state["namespace"] + "." + name
    return None


def import_module(name, package=None):
    state = _state_from_stack()
    if state is None:
        return None
    return importlib.import_module(_find_local(state, name) or name, package)


class _ScopedLoader:
    def __init__(self, loader, state):
        self.loader = loader
        self.state = state

    def create_module(self, spec):
        return self.loader.create_module(spec)

    def exec_module(self, module):
        def scoped_import(name, globals=None, locals=None, fromlist=(), level=0):
            local = _find_local(self.state, name) if level == 0 else None
            if local is None:
                return builtins.__import__(name, globals, locals, fromlist, level)
            if fromlist:
                return builtins.__import__(local, globals, locals, fromlist, 0)
            importlib.import_module(local)
            return sys.modules[self.state["namespace"] + "." + name.partition(".")[0]]

        module.__dict__["__builtins__"] = dict(vars(builtins), __import__=scoped_import)
        self.loader.exec_module(module)


class _Finder:
    def find_spec(self, name, path=None, target=None):
        state = _ACTIVE.get(name.partition(".")[0])
        if state is None:
            return None
        spec = PathFinder.find_spec(name, path)
        if spec is not None and spec.loader is not None:
            spec.loader = _ScopedLoader(spec.loader, state)
        return spec


_FINDER = _Finder()


def load_module(file_path, plugin_id, cache_path):
    from elyxcore.assets import Assets
    from elyxcore.localization import Strings
    from elyxcore.settings import SettingsController
    from packaging.version import Version

    namespace = _PREFIX + plugin_id
    unload(plugin_id)
    Path(cache_path).mkdir(parents=True, exist_ok=True)
    root = Path(tempfile.mkdtemp(prefix=plugin_id + "-", dir=cache_path))
    try:
        with ZipFile(file_path) as archive:
            files, refmap, meta, main = _read(archive)
            loc = _strings(archive, files, refmap)
            if meta["id"] != plugin_id:
                raise ValueError("Elyx archive ID does not match the installed plugin")
            if meta.get("requires"):
                from java import jclass
                required = meta["requires"]
                if not isinstance(required, dict):
                    raise ValueError("Elyx requires must be a mapping")
                installed = jclass("com.exteragram.messenger.plugins.PluginsController").getInstance().plugins
                for item in required:
                    match = re.fullmatch(r"([a-zA-Z0-9_]{2,32})(?:\s*\(([0-9.]+)\))?", item)
                    if match is None:
                        raise ValueError(f"Invalid Elyx plugin dependency: {item}")
                    other = installed.get(match[1])
                    if other is None or not other.isEnabled() or (match[2] and Version(other.getVersion()) < Version(match[2])):
                        raise ValueError(f"Enable the required plugin first: {item}")
            for name, entry in files.items():
                dest = root / name
                dest.parent.mkdir(parents=True, exist_ok=True)
                with archive.open(entry) as source, dest.open("xb") as output:
                    shutil.copyfileobj(source, output)

        main_path = Path(main)
        # The entry point lives in a package rooted at the archive, not on sys.path.
        sources = list(dict.fromkeys((root, root / main_path.parent)))
        package = ModuleType(namespace)
        package.__spec__ = ModuleSpec(namespace, loader=None, is_package=True)
        package.__path__ = [str(x) for x in sources]
        package.__package__ = namespace
        assets_path = root / refmap.get("assets", "assets")
        environment = {"metainfo": meta, "refmap": refmap, "strings": Strings(loc),
                       "settings": SettingsController(plugin_id), "plugin_id": plugin_id,
                       "assets": Assets(assets_path) if assets_path.is_dir() else None}
        _ACTIVE[namespace] = {"root": root, "namespace": namespace, "sources": sources, "environment": environment}
        sys.modules[namespace] = package
        if _FINDER not in sys.meta_path:
            sys.meta_path.insert(0, _FINDER)
        module_parts = (*main_path.parts[:-1], main_path.stem)
        if main_path.stem == "__init__" and len(module_parts) > 1:
            module_parts = module_parts[:-1]
        module = importlib.import_module(namespace + "." + ".".join(module_parts))
        if Path(module.__file__).resolve() != (root / main).resolve():
            raise ImportError("Elyx entry point resolved to a different file")
        return module
    except BaseException:
        unload(plugin_id)
        shutil.rmtree(root, ignore_errors=True)
        raise


def unload(plugin_id):
    namespace = _PREFIX + plugin_id
    state = _ACTIVE.pop(namespace, None)
    if state is not None:
        for name in tuple(sys.modules):
            if name == namespace or name.startswith(namespace + "."):
                sys.modules.pop(name, None)
        for key in tuple(sys.path_importer_cache):
            if key == str(state["root"]) or key.startswith(str(state["root"]) + "/"):
                sys.path_importer_cache.pop(key, None)
        shutil.rmtree(state["root"], ignore_errors=True)
    if not _ACTIVE and _FINDER in sys.meta_path:
        sys.meta_path.remove(_FINDER)
