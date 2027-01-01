# KiraGram custom fonts

Kira Settings → Appearance → Fonts contains two independent roles, Names and titles and Messages and app text. Each role supports Default, bundled presets, or a TTF/OTF file selected via Android's Storage Access Framework. Tap a downloaded font document inside the app or open a supported font MIME type from a file manager to choose its role. Font files are validated, limited to 20 MiB and copied into private storage. A restart is required so cached text layouts and paints use the new face. Resetting one role does not reset the other. When the titles role is Default, it follows the base app typography, including the selected body font. Code/monospace, specialty fonts, password fields, WebViews and OS-rendered notifications are not intentionally overridden.

Bundled fonts: Tajawal, Amiri and Almarai (Google Fonts OFL distribution; licenses alongside the assets), plus the existing app assets for Roboto and Merriweather. Android may use glyph fallbacks for scripts a face lacks. Some custom components can still render an explicit special-purpose font.

## Device acceptance checklist (not yet verified)

- Default/Default: compare list, chat, calls and settings to previous build.
- Names = Tajawal, Body = Amiri: compare list, search, contact, profile, chat header, sender/forward/reply name, private call and group call name against message, preview, button, input and settings text. Try the reverse combination.
- Reset each role separately, restart after each change, and confirm the other stays selected.
- Pick a valid local TTF and OTF, delete the original, restart and verify persistence. Tap a font sent in a chat and use a file manager with a recognized font MIME type; each should ask which role to apply to. Cancel should not save anything.
- Try damaged or renamed non-font files and a file over 20 MiB; verify the existing settings remain intact.
- Try Arabic/RTL and Latin text, mixed emoji, bold/italic messages, code blocks, landscape/tablet, and password inputs.
