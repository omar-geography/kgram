# Telegyou/kgram: reflection & hook utilities compatible with exteraGram SDK (exteraSquad, GPL-3.0-or-later).
import traceback

from android_utils import log


_PRIMITIVE_BOXES = {
    "boolean": "java.lang.Boolean",
    "byte": "java.lang.Byte",
    "char": "java.lang.Character",
    "short": "java.lang.Short",
    "int": "java.lang.Integer",
    "long": "java.lang.Long",
    "float": "java.lang.Float",
    "double": "java.lang.Double",
    "void": "java.lang.Void",
}


def find_class(name):
    if not isinstance(name, str) or not name.strip():
        return None
    name = name.strip()
    try:
        from java import jclass
        return jclass(name)
    except Exception:
        pass
    try:
        from java import jclass
        loader = jclass("org.telegram.messenger.ApplicationLoader").applicationContext.getClassLoader()
        cls_cls = jclass("java.lang.Class")
        return cls_cls.forName(name, False, loader)
    except Exception:
        return None


def _resolve_field(clazz, field_name):
    current = clazz
    while current is not None:
        try:
            return current.getDeclaredField(field_name)
        except Exception:
            try:
                current = current.getSuperclass()
            except Exception:
                return None
    return None


def get_private_field(obj, field_name):
    if obj is None or not isinstance(field_name, str):
        return None
    try:
        field = _resolve_field(obj.getClass(), field_name)
        if field is None:
            return None
        field.setAccessible(True)
        return field.get(obj)
    except Exception as e:
        log("Error accessing field '%s' on %s: %s\n%s" % (field_name, obj, e, traceback.format_exc()))
        return None


def set_private_field(obj, field_name, new_value):
    if obj is None or not isinstance(field_name, str):
        return False
    try:
        field = _resolve_field(obj.getClass(), field_name)
        if field is None:
            return False
        field.setAccessible(True)
        field.set(obj, new_value)
        return True
    except Exception as e:
        log("Error setting field '%s' on %s: %s\n%s" % (field_name, obj, e, traceback.format_exc()))
        return False


def _java_class_of(clazz):
    if clazz is None:
        return None
    if hasattr(clazz, "getDeclaredField"):
        return clazz
    try:
        return clazz.getClass()
    except Exception:
        return None


def get_static_private_field(clazz, field_name):
    if clazz is None or not isinstance(field_name, str):
        return None
    try:
        java_clazz = _java_class_of(clazz)
        if java_clazz is None:
            return None
        field = _resolve_field(java_clazz, field_name)
        if field is None:
            return None
        field.setAccessible(True)
        return field.get(None)
    except Exception as e:
        log("Error accessing static field '%s' on %s: %s\n%s" % (field_name, clazz, e, traceback.format_exc()))
        return None


def set_static_private_field(clazz, field_name, new_value):
    if clazz is None or not isinstance(field_name, str):
        return False
    try:
        java_clazz = _java_class_of(clazz)
        if java_clazz is None:
            return False
        field = _resolve_field(java_clazz, field_name)
        if field is None:
            return False
        field.setAccessible(True)
        field.set(None, new_value)
        return True
    except Exception as e:
        log("Error setting static field '%s' on %s: %s\n%s" % (field_name, clazz, e, traceback.format_exc()))
        return False


def build_field_cache(clazz, field_names):
    cache = {}
    java_clazz = _java_class_of(clazz)
    if java_clazz is None:
        return cache
    for name in field_names:
        field = _resolve_field(java_clazz, name)
        if field is not None:
            try:
                field.setAccessible(True)
            except Exception:
                pass
            cache[name] = field
    return cache


def to_java_string(value):
    if value is None:
        return None
    try:
        from java import jclass
        return jclass("java.lang.String")(str(value))
    except Exception:
        return str(value)


__all__ = [
    "find_class",
    "get_private_field",
    "set_private_field",
    "get_static_private_field",
    "set_static_private_field",
    "build_field_cache",
    "to_java_string",
]
