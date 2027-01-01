# Plugin SDK Python source

This is the source of truth for the Python plugin SDK that ships in
`TMessagesProj/src/plugin/assets/plugins_pysdk/sdk-<abi>.zip`.

The zip contains Python sources and the required precompiled `.pyc` files.
For a bundled SDK update, bump `_sdk_version.__version__` and use
`Tools/build-plugin-sdk-zip.py` with Python 3.11 to rebuild both ABI archives
and the outer `v.txt` before the plugin-flavor APK is built. Downloaded SDK
updates use the separate signature workflow in `Tools/sign-plugin-sdk.ps1`.

To verify the committed archives match this tree without writing anything:
```sh
py -3.11 Tools/build-plugin-sdk-zip.py --check
```

## Requirements

Two requirements come from `PythonPluginsEngine`:

- `_sdk_version`, `base_plugin` and `plugin_settings` must ship as `.pyc`.
- `_sdk_version.__start__()` must return a truthy value, and its
  `__version__` becomes `SDK_VERSION`, which gates plugins declaring
  `__sdk_version__`. The build derives `v.txt` from that same string so the
  two cannot drift.

`elyx` is not a directory here. The host publishes it at runtime as an alias of
`elyxcore` (`PythonPluginsEngine.initSdk`), so plugins can `import elyx` even
though the archive only ships `elyxcore/`.

## Notes

- Both ABI archives are byte-identical: the SDK is pure Python with no native
  code. The split exists only because the host looks up the archive by ABI.
- Archive entries use a fixed timestamp so rebuilds are reproducible, and the
  `.pyc` files record bare module filenames rather than absolute build paths.

## Structured exteraGram plugins

The plugin flavor recognizes `.elyx`, `.eaf`, `.elyx.zip`, and `.eaf.zip`, as
well as ordinary single-file `.plugin` files. Structured archives use the
exteraGram `refmap` and `metainfo` layout. They are stored unmodified and loaded
from a private runtime directory when enabled. The install preview reads
metadata without running plugin code. Password-protected archives and archives
that require bundled wheel files are currently unsupported; regular Python
package requirements use the existing dependency installer.

The in-app store uses the same default Telegram folder as exteraGram, without
joining channels automatically. It lists attachments from posts (including rich
posts), shows names, authors and versions from their metadata, and supports
search, sorting and category filters. It can open the original post or hand the
selected file to the normal KGram installation confirmation. Custom Git
repositories and offline repository indexing are not yet supported.

Archive regression tests (host CPython 3.11 with PyYAML and packaging installed):

```sh
python3.11 -B Tools/test-plugin-elyx-archives.py
```
