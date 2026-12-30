#!/usr/bin/env python3
"""Generate PawDL Android adaptive, monochrome, legacy, and in-app logo PNGs.

Reads `branding/pawdl.png` (falls back to `pawdl.png` at repo root) containing
a white logo on a pure #000000 background, converts luminance to anti-aliased
alpha, applies radial safe-zone fitting so diagonal paw toes never clip on
circle/squircle launchers, and writes all required Android resource PNGs.
"""

from __future__ import annotations

import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw

REPO_ROOT = Path(__file__).resolve().parent.parent
CANDIDATE_INPUTS = (
    REPO_ROOT / "branding" / "pawdl.png",
    REPO_ROOT / "pawdl.png",
)
RES_DIR = REPO_ROOT / "app" / "src" / "main" / "res"

ADAPTIVE_SIZES: dict[str, int] = {
    "mdpi": 108,
    "hdpi": 162,
    "xhdpi": 216,
    "xxhdpi": 324,
    "xxxhdpi": 432,
}

LEGACY_SIZES: dict[str, int] = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

ADAPTIVE_SAFE_RADIUS_RATIO = 0.285  # ~61.5dp diameter inside 66dp safe zone of 108dp canvas
LEGACY_SQUARE_RADIAL_FIT = 0.39     # 78% of half-canvas diameter on rounded-square icon
LEGACY_ROUND_RADIAL_FIT = 0.37      # 74% of half-canvas diameter on circular icon
LOGO_MARK_CANVAS = 512
LOGO_MARK_PADDING = 24
SUPERSAMPLE = 4


def find_source_image() -> Path:
    for candidate in CANDIDATE_INPUTS:
        if candidate.is_file():
            return candidate
    searched = ", ".join(str(p.relative_to(REPO_ROOT)) for p in CANDIDATE_INPUTS)
    raise FileNotFoundError(
        f"Could not find source logo. Expected one of: {searched}"
    )


def extract_alpha_mask(source_path: Path) -> Image.Image:
    """Convert white-on-black logo into a tight-cropped grayscale alpha mask."""
    with Image.open(source_path) as raw:
        rgba = raw.convert("RGBA")
        # Composite onto pure #000000 first so any pre-existing transparency stays 0.
        black_bg = Image.new("RGBA", rgba.size, (0, 0, 0, 255))
        flattened = Image.alpha_composite(black_bg, rgba)
        luma = flattened.convert("L")

    # Tight-crop to non-transparent pixels (alpha > 10).
    bbox_mask = luma.point(lambda p: 255 if p > 10 else 0, mode="L")
    bbox = bbox_mask.getbbox()
    if bbox is None:
        raise ValueError(f"Source image appears completely black/empty: {source_path}")
    return luma.crop(bbox)


def compute_max_visible_radius(alpha_mask: Image.Image, threshold: int = 32) -> float:
    """Compute maximum Euclidean distance from artwork center to any visible pixel."""
    w, h = alpha_mask.size
    cx = (w - 1) / 2.0
    cy = (h - 1) / 2.0
    pixels = alpha_mask.load()
    max_r_sq = 0.0

    for y in range(h):
        dy = y - cy
        dy_sq = dy * dy
        for x in range(w):
            if pixels[x, y] > threshold:
                dx = x - cx
                r_sq = dx * dx + dy_sq
                if r_sq > max_r_sq:
                    max_r_sq = r_sq

    if max_r_sq <= 0.0:
        raise ValueError("No visible logo pixels found above alpha threshold.")
    return math.sqrt(max_r_sq)


def white_rgba_from_alpha(alpha_mask: Image.Image) -> Image.Image:
    """Build pure-white RGBA image using the provided grayscale image as alpha."""
    out = Image.new("RGBA", alpha_mask.size, (255, 255, 255, 0))
    out.putalpha(alpha_mask)
    return out


def render_radial_fit_alpha(
    cropped_alpha: Image.Image,
    canvas_size: int,
    safe_radius_ratio: float,
    max_r: float,
) -> Image.Image:
    """Scale and center the alpha mask so farthest visible pixel <= safe_radius_ratio * canvas_size."""
    target_r = canvas_size * safe_radius_ratio
    scale = target_r / max_r
    new_w = max(1, int(round(cropped_alpha.width * scale)))
    new_h = max(1, int(round(cropped_alpha.height * scale)))

    resized = cropped_alpha.resize((new_w, new_h), Image.Resampling.LANCZOS)
    canvas = Image.new("L", (canvas_size, canvas_size), 0)
    offset_x = (canvas_size - new_w) // 2
    offset_y = (canvas_size - new_h) // 2
    canvas.paste(resized, (offset_x, offset_y))
    return canvas


def build_rounded_square_mask(size: int, corner_ratio: float = 0.20) -> Image.Image:
    """Create a 4x supersampled anti-aliased rounded-square alpha mask."""
    big = size * SUPERSAMPLE
    mask = Image.new("L", (big, big), 0)
    draw = ImageDraw.Draw(mask)
    radius = int(round(big * corner_ratio))
    draw.rounded_rectangle((0, 0, big - 1, big - 1), radius=radius, fill=255)
    return mask.resize((size, size), Image.Resampling.LANCZOS)


def build_circle_mask(size: int) -> Image.Image:
    """Create a 4x supersampled anti-aliased circular alpha mask."""
    big = size * SUPERSAMPLE
    mask = Image.new("L", (big, big), 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse((0, 0, big - 1, big - 1), fill=255)
    return mask.resize((size, size), Image.Resampling.LANCZOS)


def render_legacy_icon(
    cropped_alpha: Image.Image,
    size: int,
    max_r: float,
    radial_fit_ratio: float,
    round_shape: bool,
) -> Image.Image:
    """Render a legacy API 24-25 launcher icon on a #141418 masked background."""
    # Note: for a light pastel Material You background (system_accent1_100), swap foreground paws to dark.
    bg_mask = build_circle_mask(size) if round_shape else build_rounded_square_mask(size)
    # Supersample logo placement for extra crisp curves on small legacy sizes.
    big = size * SUPERSAMPLE
    big_logo_alpha = render_radial_fit_alpha(cropped_alpha, big, radial_fit_ratio, max_r)
    logo_alpha = big_logo_alpha.resize((size, size), Image.Resampling.LANCZOS)

    icon = Image.new("RGBA", (size, size), (20, 20, 24, 0))  # #141418
    icon.putalpha(bg_mask)
    logo_rgba = white_rgba_from_alpha(logo_alpha)
    icon.alpha_composite(logo_rgba)
    # Clip final alpha cleanly to the outer shape mask so anti-aliased edges never spill.
    final_alpha = icon.getchannel("A")
    clipped_pixels = [min(a, b) for a, b in zip(final_alpha.getdata(), bg_mask.getdata())]
    clipped_alpha = Image.new("L", (size, size))
    clipped_alpha.putdata(clipped_pixels)
    icon.putalpha(clipped_alpha)
    return icon


def render_logo_mark(cropped_alpha: Image.Image) -> Image.Image:
    """Render a tight-cropped transparent RGBA logo mark (512x512 max, 24px padding)."""
    inner = LOGO_MARK_CANVAS - 2 * LOGO_MARK_PADDING
    w, h = cropped_alpha.size
    scale = inner / max(w, h)
    new_w = max(1, int(round(w * scale)))
    new_h = max(1, int(round(h * scale)))
    resized_alpha = cropped_alpha.resize((new_w, new_h), Image.Resampling.LANCZOS)

    canvas_alpha = Image.new("L", (LOGO_MARK_CANVAS, LOGO_MARK_CANVAS), 0)
    offset_x = (LOGO_MARK_CANVAS - new_w) // 2
    offset_y = (LOGO_MARK_CANVAS - new_h) // 2
    canvas_alpha.paste(resized_alpha, (offset_x, offset_y))
    return white_rgba_from_alpha(canvas_alpha)


def main() -> int:
    source_path = find_source_image()
    print(f"Generating PawDL icons from: {source_path.relative_to(REPO_ROOT)}")

    cropped_alpha = extract_alpha_mask(source_path)
    max_r = compute_max_visible_radius(cropped_alpha, threshold=32)
    print(f"Tight crop size: {cropped_alpha.size[0]}x{cropped_alpha.size[1]}, max_r={max_r:.2f}px")

    # 1. Adaptive foreground & Android 13+ monochrome layers (108dp base)
    for density, size in ADAPTIVE_SIZES.items():
        out_dir = RES_DIR / f"mipmap-{density}"
        out_dir.mkdir(parents=True, exist_ok=True)
        alpha = render_radial_fit_alpha(
            cropped_alpha=cropped_alpha,
            canvas_size=size,
            safe_radius_ratio=ADAPTIVE_SAFE_RADIUS_RATIO,
            max_r=max_r,
        )
        rgba = white_rgba_from_alpha(alpha)
        rgba.save(out_dir / "ic_launcher_foreground.png", format="PNG", optimize=True)
        rgba.save(out_dir / "ic_launcher_monochrome.png", format="PNG", optimize=True)
        print(f"  mipmap-{density}: foreground + monochrome ({size}x{size})")

    # 2. Legacy launcher icons (API 24-25, 48dp base)
    for density, size in LEGACY_SIZES.items():
        out_dir = RES_DIR / f"mipmap-{density}"
        out_dir.mkdir(parents=True, exist_ok=True)

        sq_icon = render_legacy_icon(
            cropped_alpha=cropped_alpha,
            size=size,
            max_r=max_r,
            radial_fit_ratio=LEGACY_SQUARE_RADIAL_FIT,
            round_shape=False,
        )
        sq_icon.save(out_dir / "ic_launcher.png", format="PNG", optimize=True)

        round_icon = render_legacy_icon(
            cropped_alpha=cropped_alpha,
            size=size,
            max_r=max_r,
            radial_fit_ratio=LEGACY_ROUND_RADIAL_FIT,
            round_shape=True,
        )
        round_icon.save(out_dir / "ic_launcher_round.png", format="PNG", optimize=True)

        # Clean up any stale template .webp files that conflict with AAPT2.
        for stale_name in ("ic_launcher.webp", "ic_launcher_round.webp"):
            stale = out_dir / stale_name
            if stale.exists():
                stale.unlink()
                print(f"  Removed conflicting {stale.relative_to(REPO_ROOT)}")

        print(f"  mipmap-{density}: ic_launcher + ic_launcher_round ({size}x{size})")

    # 3. In-app transparent logo mark (512x512, 24px padding)
    drawable_nodpi = RES_DIR / "drawable-nodpi"
    drawable_nodpi.mkdir(parents=True, exist_ok=True)
    logo_mark = render_logo_mark(cropped_alpha)
    logo_mark_path = drawable_nodpi / "pawdl_logo_mark.png"
    logo_mark.save(logo_mark_path, format="PNG", optimize=True)
    print(f"  drawable-nodpi/pawdl_logo_mark.png ({LOGO_MARK_CANVAS}x{LOGO_MARK_CANVAS})")

    print("Done generating PawDL launcher and branding icons.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
