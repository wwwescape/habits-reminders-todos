"""Generates the Habits, Reminders & Todos logo and launcher icons.

The glyph is Material Symbols Outlined "alarm_on" (FILL 0, wght 400, GRAD 0, opsz 24): an alarm
clock with a check mark. It stands for the app's idea of reminders that ring until the task or
habit is done.

Outputs follow the sibling apps' conventions: #2A7FFF glyph on white, a monochrome variant for
themed icons, a white status-bar icon, assets/logo.svg, and design/ PNGs for store listings.

Usage: python scripts/generate_icons.py   (needs resvg-py: pip install resvg-py)
"""

from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
BLUE = "#2A7FFF"

# alarm_on, viewBox 0 -960 960 960.
GLYPH = (
    "m438-298 226-226-57-57-169 169-85-85-57 57 142 142Zm42 218q-75 0-140.5-28.5t-114-77q-48.5-48.5"
    "-77-114T120-440q0-75 28.5-140.5t77-114q48.5-48.5 114-77T480-800q75 0 140.5 28.5t114 77q48.5 48.5"
    " 77 114T840-440q0 75-28.5 140.5t-77 114q-48.5 48.5-114 77T480-80Zm0-360ZM224-866l56 56-170 170"
    "-56-56 170-170Zm512 0 170 170-56 56-170-170 56-56ZM480-160q117 0 198.5-81.5T760-440q0-117-81.5"
    "-198.5T480-720q-117 0-198.5 81.5T200-440q0 117 81.5 198.5T480-160Z"
)


def vector(width_dp, viewport, body):
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:width="{width_dp}dp"\n'
        f'    android:height="{width_dp}dp"\n'
        f'    android:viewportWidth="{viewport}"\n'
        f'    android:viewportHeight="{viewport}">\n'
        f"{body}"
        "</vector>\n"
    )


def path(color, indent="    "):
    return (
        f"{indent}<path\n"
        f'{indent}    android:fillColor="{color}"\n'
        f'{indent}    android:pathData="{GLYPH}" />\n'
    )


def group(scale, tx, ty, color):
    return (
        "    <group\n"
        f'        android:scaleX="{scale}"\n'
        f'        android:scaleY="{scale}"\n'
        f'        android:translateX="{tx}"\n'
        f'        android:translateY="{ty}">\n'
        f"{path(color, '        ')}"
        "    </group>\n"
    )


def write(rel, text):
    target = RES / rel if not rel.startswith("/") else ROOT / rel[1:]
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(text, encoding="utf-8", newline="\n")


def main():
    # Adaptive icon: 108dp canvas with the glyph inside the 66dp safe zone (same placement as
    # the sibling apps).
    write("drawable/ic_launcher_foreground.xml", vector(108, 1200, group(0.5625, 330, 870, BLUE)))
    write("drawable/ic_launcher_monochrome.xml", vector(108, 1200, group(0.5625, 330, 870, "#FFFFFFFF")))
    write("drawable-nodpi/splash_icon.xml", vector(108, 1200, group(0.5625, 330, 870, BLUE)))
    write(
        "drawable/ic_launcher_background.xml",
        vector(108, 108, '    <path\n        android:fillColor="#FFFFFFFF"\n        android:pathData="M0,0h108v108h-108z" />\n'),
    )
    write(
        "drawable-nodpi/ic_app_icon.xml",
        vector(
            48,
            1200,
            '    <path\n        android:fillColor="#FFFFFFFF"\n        android:pathData="M0,0h1200v1200h-1200z" />\n'
            + group(0.8125, 210, 990, BLUE),
        ),
    )
    write("drawable-nodpi/ic_logo_mark.xml", vector(48, 960, '    <group android:translateY="960">\n' + path(BLUE, "        ") + "    </group>\n"))
    write("drawable/ic_stat_reminder.xml", vector(24, 960, '    <group android:translateY="960">\n' + path("#FFFFFFFF", "        ") + "    </group>\n"))
    adaptive = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@drawable/ic_launcher_background" />\n'
        '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
        '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
        "</adaptive-icon>\n"
    )
    write("mipmap-anydpi-v26/ic_launcher.xml", adaptive)
    write("mipmap-anydpi-v26/ic_launcher_round.xml", adaptive)

    logo = f'<svg xmlns="http://www.w3.org/2000/svg" height="24px" viewBox="0 -960 960 960" width="24px" fill="{BLUE}"><path d="{GLYPH}"/></svg>\n'
    write("/assets/logo.svg", logo)

    import resvg_py

    def png(svg, out):
        (ROOT / "design").mkdir(exist_ok=True)
        (ROOT / "design" / out).write_bytes(bytes(resvg_py.svg_to_bytes(svg_string=svg)))

    # Store icon: full-bleed white square, glyph at the same proportion as the launcher icon.
    png(
        f'<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 1200 1200">'
        f'<rect width="1200" height="1200" fill="#fff"/>'
        f'<g transform="translate(210 990) scale(0.8125)"><path fill="{BLUE}" d="{GLYPH}"/></g></svg>',
        "logo-playstore-512.png",
    )
    png(
        f'<svg xmlns="http://www.w3.org/2000/svg" width="960" height="960" viewBox="0 -960 960 960">'
        f'<path fill="{BLUE}" d="{GLYPH}"/></svg>',
        "logo-source.png",
    )


if __name__ == "__main__":
    main()
