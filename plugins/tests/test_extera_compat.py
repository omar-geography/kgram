import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "python")))

import base_plugin
import client_utils
import hook_utils
import plugin_settings
from extera_utils import get_caller, metadata_parser
from ui import settings as ui_settings


class _FakeField:
    def __init__(self, store, name):
        self.store = store
        self.name = name
        self.accessible = False

    def setAccessible(self, value):
        self.accessible = bool(value)

    def get(self, obj):
        return self.store[self.name]

    def set(self, obj, value):
        self.store[self.name] = value


class _FakeClass:
    def __init__(self, fields, parent=None):
        self.fields = fields
        self.parent = parent

    def getDeclaredField(self, name):
        if name not in self.fields:
            raise KeyError(name)
        return _FakeField(self.fields, name)

    def getSuperclass(self):
        return self.parent


class _FakeObj:
    def __init__(self, clazz):
        self._clazz = clazz

    def getClass(self):
        return self._clazz


class ExteraCompatTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self._old_dir = base_plugin.SETTINGS_DIR
        base_plugin.SETTINGS_DIR = self._tmp.name

    def tearDown(self):
        base_plugin.SETTINGS_DIR = self._old_dir
        self._tmp.cleanup()

    def test_hook_utils_superclass_traversal_and_cache(self):
        parent = _FakeClass({"inherited": "base_val"})
        child = _FakeClass({"own": 1}, parent=parent)
        obj = _FakeObj(child)

        self.assertEqual(hook_utils.get_private_field(obj, "inherited"), "base_val")
        self.assertTrue(hook_utils.set_private_field(obj, "inherited", "updated"))
        self.assertEqual(hook_utils.get_private_field(obj, "inherited"), "updated")
        self.assertEqual(hook_utils.get_static_private_field(child, "inherited"), "updated")
        self.assertTrue(hook_utils.set_static_private_field(child, "own", 42))
        cache = hook_utils.build_field_cache(child, ["own", "inherited", "missing"])
        self.assertEqual(set(cache.keys()), {"own", "inherited"})

    def test_settings_descriptors_match_exteragram_fields(self):
        sw = ui_settings.Switch(key="k", text="t", disabled=True, subtext="s")
        self.assertTrue(sw.disabled)
        self.assertEqual(sw.subtext, "s")
        inp = ui_settings.Input(key="i", text="t", hint="h", max_length=10, disabled=True)
        self.assertEqual(inp.hint, "h")
        self.assertEqual(inp.max_length, 10)
        sel = ui_settings.Selector(key="s", text="t", items=["a", "b"], subtext="sub", disabled=True)
        self.assertEqual(sel.subtext, "sub")
        hdr = ui_settings.Header(text="H", subtext="Sub")
        self.assertEqual(hdr.subtext, "Sub")

    def test_base_plugin_hooks_metadata_and_settings(self):
        class Demo(base_plugin.BasePlugin):
            id = "demo_compat"
            name = "Demo Compat"
            version = "2.0"

        p = Demo()
        p.add_hook("TL_messages_sendMessage")
        p.add_on_send_message_hook(priority=5)
        p.remove_hook("TL_messages_sendMessage")
        self.assertEqual(p._registered_hooks, [])
        p.unhook_all()
        self.assertEqual(p._send_message_hooks, [])

        meta = p.get_metadata()
        self.assertEqual(meta.to_dict()["version"], "2.0")

        plugin_settings.set_setting("demo_compat", "nested", {"a": 1})
        self.assertTrue(plugin_settings.has_setting("demo_compat", "nested"))
        ctrl = plugin_settings.SettingsController("demo_compat")
        self.assertIn("nested", ctrl)
        got = ctrl.get_setting("nested")
        got["a"] = 999
        self.assertEqual(ctrl.get_setting("nested")["a"], 1)
        ctrl.remove_setting("nested")
        self.assertFalse(ctrl.has_setting("nested"))

    def test_metadata_parser_and_get_caller(self):
        src = '__id__: str = "x"\n__name__ = "X Plugin"\n__version__ = "1.2.3"\n'
        parsed = metadata_parser.parse_metadata_source(src)
        self.assertEqual(parsed, {"id": "x", "name": "X Plugin", "version": "1.2.3"})
        self.assertEqual(get_caller.get_caller_name(depth=1), "test_extera_compat")

    def test_client_utils_constants(self):
        self.assertEqual(client_utils.GLOBAL_QUEUE, "globalQueue")
        self.assertEqual(client_utils.STAGE_QUEUE, "stageQueue")
        self.assertEqual(client_utils.PLUGINS_QUEUE, "pluginsQueue")
        self.assertTrue(callable(client_utils.get_user_id))
        self.assertTrue(callable(client_utils.get_top_fragment))


if __name__ == "__main__":
    unittest.main()
