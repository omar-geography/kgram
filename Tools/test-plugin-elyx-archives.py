"""Host regressions for exteraGram's structured plugin format (requires PyYAML)."""

import json
from pathlib import Path
import py_compile
import sys
import tempfile
from types import ModuleType, SimpleNamespace
import unittest
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "sdk_pysrc"))
java = ModuleType("java")
java.jclass = lambda name: SimpleNamespace(OnClickListener=object, Callback=object, Callback2=object,
                                           Callback3=object, CallbackReturn=object)
java.dynamic_proxy = lambda *interfaces: object
sys.modules["java"] = java
sys.modules["plugin_settings"] = ModuleType("plugin_settings")
import elyxcore
sys.modules["elyx"] = elyxcore
from elyxcore import _archive
from extera_utils.get_caller import wduiQ


class ArchiveTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.cache = self.root / "runtime"

    def make(self, filename, files):
        path = self.root / filename
        with ZipFile(path, "w") as archive:
            for name, value in files.items():
                archive.writestr(name, value)
        return path

    def test_reads_yaml_without_running_entrypoint_even_with_plugin_suffix(self):
        file = self.make("renamed.plugin", {
            "refmap.yml": "metainfo: plugin/meta.yml\nmain: plugin/main.py\nstrings: plugin/i18n\n",
            "plugin/meta.yml": "id: sample_test\nname: Example\ndescription: '{desc}'\nsdk_version: '>=1.4.0'\nrequirements: [requests, PyYAML]\n",
            "plugin/i18n/strings_en.yml": "desc: Example description",
            "plugin/main.py": "raise RuntimeError('must not execute at preview')",
        })
        metadata = _archive.read_metadata(file)
        self.assertEqual(metadata["id"], "sample_test")
        self.assertEqual(metadata["name"], "Example")
        self.assertEqual(metadata["description"], "Example description")
        self.assertEqual(metadata["sdk_version"], ">=1.4.0")
        self.assertEqual(metadata["requirements"], "requests,PyYAML")

    def test_supports_alias_and_merge_keys_in_eaf_metadata(self):
        file = self.make("BlurBGMessage.eaf", {
            "refmap.yml": "metainfo: BlurBGMessage/meta.yml\nmain: BlurBGMessage/main.py\n",
            "BlurBGMessage/meta.yml": "common: &common\n  author: Test author\n  version: '2.0'\n"
                                      "<<: *common\nid: blur_test\nname: &title Blur\ndescription: *title\n",
            "BlurBGMessage/main.py": "value = 42",
        })
        self.assertEqual(_archive.read_metadata(file), {"id": "blur_test", "name": "Blur",
                         "description": "Blur", "version": "2.0", "author": "Test author"})
        self.addCleanup(_archive.unload, "blur_test")
        self.assertEqual(_archive.load_module(file, "blur_test", self.cache).value, 42)

    def test_rejects_recursive_aliases_oversized_expansions_and_python_tags(self):
        expanded = "a0: &a0 [leaf]\n" + "".join(
            f"a{i}: &a{i} [*a{i-1}, *a{i-1}]\n" for i in range(1, 21)
        )
        for data, error in (("value: &loop [*loop]", "Cyclic YAML aliases"),
                            (expanded, "expansion limit exceeded"),
                            ("value: !!python/name:builtins.print ''", "could not determine a constructor")):
            with self.subTest(error=error):
                file = self.make("invalid.eaf", {"metainfo.yml": "id: example\nname: Example\n" + data,
                                                 "main.py": "value = 42"})
                with self.assertRaisesRegex(ValueError, error):
                    _archive.read_metadata(file)

    def test_runs_nested_source_with_scoped_imports_assets_and_localization(self):
        for plugin_id, value in (("sample_one", 42), ("sample_two", 5)):
            self.addCleanup(_archive.unload, plugin_id)
            file = self.make(plugin_id + ".eaf.zip", {
                "refmap.json": json.dumps({"main": "src/main.py", "assets": "res", "strings": "locales"}),
                "metainfo.json": json.dumps({"id": plugin_id, "name": "Example"}),
                "src/main.py": "from elyx import get_environment, import_module, strings\n"
                               "from .relative import value\nimport helper\n"
                               "from extera_utils.get_caller import wduiQ\n"
                               "loaded = (value, helper.value, import_module('helper').value, strings['hello'], wduiQ(__name__))\n",
                "src/relative.py": "value = 7",
                "src/helper.py": f"value = {value}",
                "locales/strings_en.json": '{"hello":"Hello"}',
                "res/greeting.txt": "hello world",
            })
            module = _archive.load_module(file, plugin_id, self.cache)
            self.assertEqual(module.loaded, (7, value, value, "Hello", plugin_id))
            self.assertTrue((Path(module.__file__).parents[1] / "res/greeting.txt").is_file())
        self.assertNotIn("helper", sys.modules)
        _archive.unload("sample_one")
        self.assertFalse(any(name.startswith("_kgram_elyx_sample_one") for name in sys.modules))
        _archive.unload("sample_two")
        self.assertEqual(list(self.cache.iterdir()), [])

    def test_loads_python_311_compiled_elyx_entrypoint(self):
        src = self.root / "entry.py"
        src.write_text("value = 42\n", encoding="utf-8")
        compiled = py_compile.compile(str(src), doraise=True)
        file = self.make("compiled.elyx", {"metainfo.json": '{"id":"01_compiled","name":"Compiled"}',
                                          "main.pyc": Path(compiled).read_bytes()})
        self.addCleanup(_archive.unload, "01_compiled")
        self.assertEqual(_archive.load_module(file, "01_compiled", self.cache).value, 42)

    def test_rejects_missing_metadata_or_entry_before_install(self):
        file = self.make("ordinary.zip", {"main.py": "__id__ = 'fake'"})
        with self.assertRaisesRegex(ValueError, "must contain metainfo"):
            _archive.read_metadata(file)
        file = self.make("missing.elyx", {"metainfo.yml": "id: example\nname: Example"})
        with self.assertRaisesRegex(ValueError, "entry point"):
            _archive.read_metadata(file)

    def test_rejects_unsafe_path_without_extracting(self):
        file = self.make("invalid.elyx", {"metainfo.yml": "id: example\nname: Example", "assets/../file": "invalid"})
        with self.assertRaisesRegex(ValueError, "Invalid Elyx path"):
            _archive.read_metadata(file)
        self.assertFalse(self.cache.exists())

    def test_loader_removes_failed_import_and_extraction(self):
        file = self.make("broken.elyx", {"metainfo.json": '{"id":"broken","name":"Broken"}',
                                        "main.py": "raise ValueError('broken plugin')"})
        with self.assertRaisesRegex(ValueError, "broken plugin"):
            _archive.load_module(file, "broken", self.cache)
        self.assertEqual(list(self.cache.iterdir()), [])
        self.assertNotIn("_kgram_elyx_broken", sys.modules)


if __name__ == "__main__":
    unittest.main()
