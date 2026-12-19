#!/usr/bin/env python3
"""
Configura o projeto Android gerado por `npx cap add android`:
- Gera ícones de aplicação (legacy, round e adaptive foreground) a partir de frontend/public/icon-512.png
- Gera splash screens com a mesma cor de fundo do ícone
- Ajusta AndroidManifest.xml (HTTPS estrito) e strings.xml (nome da app)

Não modifica nenhum ficheiro fora de android-app/android/.
"""

import os
import re
import shutil
import sys
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
REPO_ROOT = ROOT.parent
ANDROID_MAIN = ROOT / "android" / "app" / "src" / "main"
ANDROID_RES = ANDROID_MAIN / "res"
ANDROID_JAVA = ANDROID_MAIN / "java"
NATIVE_SRC = ROOT / "native"
MANIFEST_PATH = ANDROID_MAIN / "AndroidManifest.xml"
ICON_SRC = REPO_ROOT / "frontend" / "public" / "icon-512.png"

MIPMAP_SIZES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

FOREGROUND_SIZES = {
    "mdpi": 108,
    "hdpi": 162,
    "xhdpi": 216,
    "xxhdpi": 324,
    "xxxhdpi": 432,
}

SPLASH_SIZES = {
    "drawable": (480, 320),
    "drawable-port-mdpi": (320, 480),
    "drawable-port-hdpi": (480, 800),
    "drawable-port-xhdpi": (720, 1280),
    "drawable-port-xxhdpi": (960, 1600),
    "drawable-port-xxxhdpi": (1280, 1920),
    "drawable-land-mdpi": (480, 320),
    "drawable-land-hdpi": (800, 480),
    "drawable-land-xhdpi": (1280, 720),
    "drawable-land-xxhdpi": (1600, 960),
    "drawable-land-xxxhdpi": (1920, 1280),
}


def sample_bg_color(img: Image.Image) -> tuple[int, int, int]:
    """Obtém a cor azul de fundo real do ícone (zona interior longe do símbolo central)."""
    rgba = img.convert("RGBA")
    w, h = rgba.size
    points = [
        (int(w * 0.15), int(h * 0.15)),
        (int(w * 0.85), int(h * 0.15)),
        (int(w * 0.15), int(h * 0.85)),
        (int(w * 0.85), int(h * 0.85)),
    ]
    samples = []
    for x, y in points:
        r, g, b, a = rgba.getpixel((x, y))
        if a > 200:
            samples.append((r, g, b))
    if not samples:
        return (0, 34, 168)
    r = sum(c[0] for c in samples) // len(samples)
    g = sum(c[1] for c in samples) // len(samples)
    b = sum(c[2] for c in samples) // len(samples)
    return (r, g, b)


def crop_inner_symbol(img: Image.Image) -> Image.Image:
    """Remove os cantos brancos/transparentes exteriores para não criar bordas no ícone adaptativo ou splash."""
    from collections import deque

    rgba = img.convert("RGBA").copy()
    pixels = rgba.load()
    w, h = rgba.size

    def is_exterior_white(r: int, g: int, b: int, a: int) -> bool:
        if a < 40:
            return True
        # Pixels claros/neutros (brancos/cinza claro) ligados aos cantos exteriores
        max_c = max(r, g, b)
        min_c = min(r, g, b)
        return max_c > 200 and (max_c - min_c) < 35

    visited = [[False] * w for _ in range(h)]
    queue = deque()
    for sx, sy in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        if is_exterior_white(*pixels[sx, sy]):
            visited[sy][sx] = True
            queue.append((sx, sy))

    while queue:
        x, y = queue.popleft()
        pixels[x, y] = (0, 0, 0, 0)
        for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if 0 <= nx < w and 0 <= ny < h and not visited[ny][nx]:
                if is_exterior_white(*pixels[nx, ny]):
                    visited[ny][nx] = True
                    queue.append((nx, ny))

    bbox = rgba.getbbox()
    if bbox:
        rgba = rgba.crop(bbox)
    return rgba


def make_square_icon(src: Image.Image, size: int, bg: tuple[int, int, int], circle: bool = False) -> Image.Image:
    canvas = Image.new("RGBA", (size, size), bg + (255,))
    inner_size = int(size * 1.04)
    resized = src.resize((inner_size, inner_size), Image.Resampling.LANCZOS)
    offset = (size - inner_size) // 2
    canvas.paste(resized, (offset, offset), resized)

    if circle:
        mask = Image.new("L", (size, size), 0)
        draw = ImageDraw.Draw(mask)
        draw.ellipse((0, 0, size - 1, size - 1), fill=255)
        result = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        result.paste(canvas, (0, 0), mask)
        return result
    return canvas


def make_adaptive_foreground(src: Image.Image, size: int) -> Image.Image:
    # A zona segura do ícone adaptativo Android é 66/108 (~61%). Usamos 64% para ótimo equilíbrio.
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    inner_size = int(size * 0.64)
    resized = src.resize((inner_size, inner_size), Image.Resampling.LANCZOS)
    offset = (size - inner_size) // 2
    canvas.paste(resized, (offset, offset), resized)
    return canvas


def generate_icons_and_splashes(bg_color: tuple[int, int, int], bg_hex: str) -> None:
    if not ICON_SRC.exists():
        print(f"[AVISO] Ícone não encontrado em {ICON_SRC}; a manter ícones padrão do Capacitor.")
        return

    raw = Image.open(ICON_SRC)
    cropped = crop_inner_symbol(raw)

    # 1. Ícones mipmap (legacy, round e foreground adaptativo)
    for density, size in MIPMAP_SIZES.items():
        target_dir = ANDROID_RES / f"mipmap-{density}"
        target_dir.mkdir(parents=True, exist_ok=True)
        make_square_icon(cropped, size, bg_color, circle=False).save(target_dir / "ic_launcher.png")
        make_square_icon(cropped, size, bg_color, circle=True).save(target_dir / "ic_launcher_round.png")

    for density, size in FOREGROUND_SIZES.items():
        target_dir = ANDROID_RES / f"mipmap-{density}"
        target_dir.mkdir(parents=True, exist_ok=True)
        make_adaptive_foreground(cropped, size).save(target_dir / "ic_launcher_foreground.png")

    # 2. Cor de fundo adaptativa
    bg_xml = ANDROID_RES / "values" / "ic_launcher_background.xml"
    bg_xml.parent.mkdir(parents=True, exist_ok=True)
    bg_xml.write_text(
        f'<?xml version="1.0" encoding="utf-8"?>\n'
        f'<resources>\n'
        f'    <color name="ic_launcher_background">{bg_hex}</color>\n'
        f'</resources>\n',
        encoding="utf-8",
    )

    # Garantir que os XMLs adaptativos apontam para @color/ic_launcher_background
    for adaptive_name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        adaptive_path = ANDROID_RES / "mipmap-anydpi-v26" / adaptive_name
        adaptive_path.parent.mkdir(parents=True, exist_ok=True)
        adaptive_path.write_text(
            '<?xml version="1.0" encoding="utf-8"?>\n'
            '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            '    <background android:drawable="@color/ic_launcher_background" />\n'
            '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
            '</adaptive-icon>\n',
            encoding="utf-8",
        )

    # 3. Splash screens
    for folder, (w, h) in SPLASH_SIZES.items():
        target_dir = ANDROID_RES / folder
        if not target_dir.exists():
            continue
        splash = Image.new("RGB", (w, h), bg_color)
        icon_dim = int(min(w, h) * 0.34)
        resized = cropped.resize((icon_dim, icon_dim), Image.Resampling.LANCZOS)
        splash.paste(resized, ((w - icon_dim) // 2, (h - icon_dim) // 2), resized)
        splash.save(target_dir / "splash.png")

    print(f"[OK] Ícones e splash screens gerados com fundo {bg_hex}.")


def copy_native_widget_files() -> None:
    native_java = NATIVE_SRC / "java"
    native_res = NATIVE_SRC / "res"

    if native_java.exists():
        for src_file in native_java.rglob("*"):
            if src_file.is_file():
                rel = src_file.relative_to(native_java)
                dest = ANDROID_JAVA / rel
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(src_file, dest)
        print("[OK] Ficheiros Java nativos (MainActivity + widgets) copiados.")

    if native_res.exists():
        for src_file in native_res.rglob("*"):
            if src_file.is_file():
                rel = src_file.relative_to(native_res)
                dest = ANDROID_RES / rel
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(src_file, dest)
        print("[OK] Recursos XML dos widgets (layouts, drawables, info) copiados.")


def configure_manifest() -> None:
    if not MANIFEST_PATH.exists():
        print(f"[ERRO] AndroidManifest.xml não encontrado em {MANIFEST_PATH}")
        sys.exit(1)

    content = MANIFEST_PATH.read_text(encoding="utf-8")

    # Forçar HTTPS (sem tráfego cleartext)
    if "android:usesCleartextTraffic=" in content:
        content = re.sub(
            r'android:usesCleartextTraffic="[^"]*"',
            'android:usesCleartextTraffic="false"',
            content,
        )
    else:
        content = content.replace(
            "<application",
            '<application\n        android:usesCleartextTraffic="false"',
            1,
        )

    # Registar os dois widgets nativos (idempotente)
    widget_receivers = """
        <receiver
            android:name=".DailyExpensesWidgetProvider"
            android:exported="true"
            android:label="@string/widget_daily_label">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
                <action android:name="pt.despesas.app.WIDGET_SWITCH_TAB" />
                <action android:name="pt.despesas.app.WIDGET_DAILY_REFRESH" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/widget_daily_expenses_info" />
        </receiver>

        <receiver
            android:name=".CycleSummaryWidgetProvider"
            android:exported="true"
            android:label="@string/widget_cycle_label">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
                <action android:name="pt.despesas.app.WIDGET_CYCLE_REFRESH" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/widget_cycle_summary_info" />
        </receiver>
    """

    if "DailyExpensesWidgetProvider" not in content:
        if "</application>" not in content:
            print("[ERRO] Tag </application> não encontrada no AndroidManifest.xml")
            sys.exit(1)
        content = content.replace("</application>", widget_receivers + "\n    </application>", 1)

    # Registar o widget unificado + serviço de lista com scroll (idempotente)
    unified_block = """
        <service
            android:name=".DailyExpensesRemoteViewsService"
            android:permission="android.permission.BIND_REMOTEVIEWS"
            android:exported="false" />

        <receiver
            android:name=".UnifiedDespesasWidgetProvider"
            android:exported="true"
            android:label="@string/widget_unified_label">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
                <action android:name="pt.despesas.app.UNIFIED_PREV_SLIDE" />
                <action android:name="pt.despesas.app.UNIFIED_NEXT_SLIDE" />
                <action android:name="pt.despesas.app.UNIFIED_SET_SLIDE" />
                <action android:name="pt.despesas.app.UNIFIED_REFRESH" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/widget_unified_info" />
        </receiver>
    """

    if "UnifiedDespesasWidgetProvider" not in content:
        if "</application>" not in content:
            print("[ERRO] Tag </application> não encontrada no AndroidManifest.xml")
            sys.exit(1)
        content = content.replace("</application>", unified_block + "\n    </application>", 1)

    MANIFEST_PATH.write_text(content, encoding="utf-8")
    print("[OK] AndroidManifest.xml atualizado (HTTPS estrito + widgets + serviço com scroll).")


def configure_strings() -> None:
    strings_path = ANDROID_RES / "values" / "strings.xml"
    if not strings_path.exists():
        return
    content = strings_path.read_text(encoding="utf-8")
    content = re.sub(
        r'<string name="app_name">[^<]*</string>',
        '<string name="app_name">Despesas</string>',
        content,
    )
    content = re.sub(
        r'<string name="title_activity_main">[^<]*</string>',
        '<string name="title_activity_main">Despesas</string>',
        content,
    )

    widget_strings = {
        "widget_unified_label": "Despesas (Painel Completo)",
        "widget_unified_desc": "Widget único com navegação entre dia anterior, hoje, próximo dia (com scroll) e resumo do ciclo.",
        "widget_daily_label": "Despesas (Por Dia)",
        "widget_daily_desc": "Despesas cobradas no dia útil anterior, hoje e próximo dia útil por abas.",
        "widget_cycle_label": "Despesas (Resumo do Ciclo)",
        "widget_cycle_desc": "Mostra o que falta pagar e o que já foi pago até à data de hoje.",
    }
    additions = []
    for key, val in widget_strings.items():
        if f'name="{key}"' not in content:
            additions.append(f'    <string name="{key}">{val}</string>')
    if additions:
        content = content.replace("</resources>", "\n".join(additions) + "\n</resources>", 1)

    strings_path.write_text(content, encoding="utf-8")
    print("[OK] strings.xml atualizado.")


def main() -> None:
    if not (ROOT / "android").exists():
        print("[ERRO] Pasta android-app/android não encontrada. Execute `npx cap add android` primeiro.")
        sys.exit(1)

    if ICON_SRC.exists():
        bg_color = sample_bg_color(Image.open(ICON_SRC))
    else:
        bg_color = (0, 34, 168)
    bg_hex = f"#{bg_color[0]:02x}{bg_color[1]:02x}{bg_color[2]:02x}"

    copy_native_widget_files()
    generate_icons_and_splashes(bg_color, bg_hex)
    configure_manifest()
    configure_strings()
    print("[CONCLUÍDO] Projeto Android configurado com sucesso.")


if __name__ == "__main__":
    main()
