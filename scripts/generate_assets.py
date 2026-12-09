"""Generates Android adaptive/launcher icons, Compose logo, Windows .ico, and MSIX Store assets from logo.jpeg or icon.jpeg."""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "logo.jpeg"
if not SOURCE.exists():
    SOURCE = ROOT / "icon.jpeg"
if not SOURCE.exists():
    raise FileNotFoundError("Neither logo.jpeg nor icon.jpeg was found in the project root.")

img = Image.open(SOURCE).convert("RGBA")

# Sample edge background color for clean adaptive padding / splash screen
bg_sample = img.getpixel((10, 10))
BG_COLOR = (bg_sample[0], bg_sample[1], bg_sample[2], 255)


def make_square(source_img: Image.Image, size: int, scale: float = 1.0, rounded: bool = False) -> Image.Image:
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0) if rounded else BG_COLOR)
    inner_size = int(size * scale)
    resized = source_img.resize((inner_size, inner_size), Image.Resampling.LANCZOS)
    offset = ((size - inner_size) // 2, (size - inner_size) // 2)
    if rounded:
        mask = Image.new("L", (inner_size, inner_size), 0)
        draw = ImageDraw.Draw(mask)
        radius = max(4, int(inner_size * 0.22))
        draw.rounded_rectangle([(0, 0), (inner_size - 1, inner_size - 1)], radius=radius, fill=255)
        canvas.paste(resized, offset, mask)
    else:
        canvas.paste(resized, offset, resized)
    return canvas


def make_round_icon(source_img: Image.Image, size: int) -> Image.Image:
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    resized = source_img.resize((size, size), Image.Resampling.LANCZOS)
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse([(0, 0), (size - 1, size - 1)], fill=255)
    canvas.paste(resized, (0, 0), mask)
    return canvas


def make_wide_tile(source_img: Image.Image, w: int, h: int) -> Image.Image:
    canvas = Image.new("RGBA", (w, h), BG_COLOR)
    icon_sz = int(h * 0.72)
    resized = make_square(source_img, icon_sz, scale=1.0, rounded=True)
    canvas.paste(resized, ((w - icon_sz) // 2, (h - icon_sz) // 2), resized)
    return canvas


# 1. Android mipmap launcher icons + adaptive foreground
android_res = ROOT / "androidApp" / "src" / "main" / "res"
mipmaps = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}
for folder, px in mipmaps.items():
    out_dir = android_res / folder
    out_dir.mkdir(parents=True, exist_ok=True)
    make_square(img, px, scale=1.0, rounded=True).save(out_dir / "ic_launcher.png")
    make_round_icon(img, px).save(out_dir / "ic_launcher_round.png")

adaptive_dir = android_res / "drawable"
adaptive_dir.mkdir(parents=True, exist_ok=True)
# Adaptive foreground is 108dp safe zone (432px for xxxhdpi)
make_square(img, 432, scale=0.72, rounded=True).save(adaptive_dir / "ic_launcher_foreground.png")

# 2. Compose shared drawable logo
shared_drawables = ROOT / "shared" / "src" / "commonMain" / "composeResources" / "drawable"
shared_drawables.mkdir(parents=True, exist_ok=True)
make_square(img, 512, scale=1.0, rounded=True).save(shared_drawables / "doflow_logo.png")

# 3. Windows .ico (multi-resolution) & tray PNG
for res_sub in ("main", "desktopMain"):
    desktop_res = ROOT / "desktopApp" / "src" / res_sub / "resources"
    desktop_res.mkdir(parents=True, exist_ok=True)
    ico_base = make_square(img, 256, scale=1.0, rounded=True)
    ico_base.save(
        desktop_res / "doflow.ico",
        format="ICO",
        sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)],
    )
    make_square(img, 64, scale=1.0, rounded=True).save(desktop_res / "doflow_tray.png")

# 4. Windows MSIX Store assets
msix_assets = ROOT / "desktopApp" / "packaging" / "msix" / "Assets"
msix_assets.mkdir(parents=True, exist_ok=True)
make_square(img, 44, scale=1.0, rounded=True).save(msix_assets / "Square44x44Logo.png")
make_square(img, 50, scale=1.0, rounded=True).save(msix_assets / "StoreLogo.png")
make_square(img, 150, scale=1.0, rounded=True).save(msix_assets / "Square150x150Logo.png")
make_square(img, 310, scale=1.0, rounded=True).save(msix_assets / "Square310x310Logo.png")
make_wide_tile(img, 310, 150).save(msix_assets / "Wide310x150Logo.png")
make_wide_tile(img, 620, 300).save(msix_assets / "SplashScreen.png")

print(f"Generated DoFlow assets cleanly from {SOURCE.name}.")
