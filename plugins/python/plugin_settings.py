"""Thread-safe settings shared by BasePlugin and Elyx plugins (exteraGram SDK compatible)."""
import copy
import threading

import base_plugin

_instances = {}
_lock = threading.RLock()


def _store(plugin_id):
    with _lock:
        if plugin_id in _instances:
            return _instances[plugin_id]
        store = base_plugin.BasePlugin()
        store.id = plugin_id
        store._load_settings()
        return store


def get_setting(plugin_id, key, default=None):
    with _lock:
        return copy.deepcopy(_store(plugin_id).get_setting(key, default))


def set_setting(plugin_id, key, value, reload_settings=False):
    with _lock:
        _store(plugin_id).set_setting(key, copy.deepcopy(value), reload_settings)


def remove_setting(plugin_id, key, reload_settings=False):
    with _lock:
        _store(plugin_id).remove_setting(key, reload_settings)


def has_setting(plugin_id, key):
    with _lock:
        return _store(plugin_id).has_setting(key)


def get_all_settings(plugin_id):
    with _lock:
        return _store(plugin_id).export_settings()


def set_all_settings(plugin_id, settings, reload_settings=True):
    with _lock:
        _store(plugin_id).import_settings(copy.deepcopy(settings), reload_settings)


def clear_settings(plugin_id):
    set_all_settings(plugin_id, {})


export_settings = get_all_settings
import_settings = set_all_settings


class SettingsController:
    def __init__(self, plugin_id):
        self.plugin_id = plugin_id

    def get_settings(self):
        return get_all_settings(self.plugin_id)

    def get_setting(self, key, default=None):
        return get_setting(self.plugin_id, key, default)

    def set_setting(self, key, value, reload_settings=False):
        set_setting(self.plugin_id, key, value, reload_settings)

    def remove_setting(self, key, reload_settings=False):
        remove_setting(self.plugin_id, key, reload_settings)

    def has_setting(self, key):
        return has_setting(self.plugin_id, key)

    def clear_settings(self):
        clear_settings(self.plugin_id)

    def export_settings(self):
        return get_all_settings(self.plugin_id)

    def import_settings(self, settings, reload_settings=True):
        set_all_settings(self.plugin_id, settings, reload_settings)

    get = __getitem__ = __call__ = get_setting
    set = __setitem__ = set_setting
    __contains__ = has_setting


__all__ = [
    "get_setting",
    "set_setting",
    "remove_setting",
    "has_setting",
    "get_all_settings",
    "set_all_settings",
    "clear_settings",
    "export_settings",
    "import_settings",
    "SettingsController",
]
