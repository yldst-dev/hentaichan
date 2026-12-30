import pathlib
import sys
from PIL import Image, ImageChops, ImageDraw, ImageFont


WIDTH_1X = 660
HEIGHT_1X = 420
RENDER_SCALE = 4


def load_font(size: int, weight: str = "regular") -> ImageFont.FreeTypeFont:
    candidates = [
        ("/System/Library/Fonts/AppleSDGothicNeo.ttc", 6 if weight == "bold" else (4 if weight == "semibold" else 2)),
        ("/System/Library/Fonts/Supplemental/Arial Unicode.ttf", 0),
        ("/usr/share/fonts/truetype/noto/NotoSansCJK-Bold.ttc" if weight == "bold" else "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc", 0),
    ]
    for path, index in candidates:
        if pathlib.Path(path).exists():
            try:
                return ImageFont.truetype(path, size=size, index=index)
            except OSError:
                try:
                    return ImageFont.truetype(path, size=size)
                except OSError:
                    continue
    return ImageFont.load_default()


def draw_arrow_badge(draw: ImageDraw.ImageDraw, cx: int, cy: int, s: int) -> None:
    pill_w = 56 * s
    pill_h = 38 * s
    draw.rounded_rectangle(
        (cx - pill_w // 2, cy - pill_h // 2, cx + pill_w // 2, cy + pill_h // 2),
        radius=pill_h // 2,
        fill="#4F378B",
    )
    shaft_half = 11 * s
    head = 7 * s
    stroke = max(2, int(2.6 * s))
    end_x = cx + shaft_half
    start_x = cx - shaft_half
    draw.line([(start_x, cy), (end_x - s, cy)], fill="#FFFFFF", width=stroke)
    draw.line([(end_x - head, cy - head), (end_x, cy)], fill="#FFFFFF", width=stroke)
    draw.line([(end_x - head, cy + head), (end_x, cy)], fill="#FFFFFF", width=stroke)
    cap_r = stroke // 2
    for px, py in [
        (start_x, cy),
        (end_x, cy),
        (end_x - head, cy - head),
        (end_x - head, cy + head),
    ]:
        draw.ellipse((px - cap_r, py - cap_r, px + cap_r, py + cap_r), fill="#FFFFFF")


def render(out_dir: pathlib.Path) -> None:
    s = RENDER_SCALE
    w = WIDTH_1X * s
    h = HEIGHT_1X * s

    img = Image.new("RGBA", (w, h), "#EBE6F5")
    draw = ImageDraw.Draw(img)

    card_box = (20 * s, 18 * s, (WIDTH_1X - 20) * s, (HEIGHT_1X - 18) * s)
    draw.rounded_rectangle(card_box, radius=24 * s, fill="#FAF8FE")

    accent_layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ad = ImageDraw.Draw(accent_layer)
    ad.ellipse((510 * s, -48 * s, 725 * s, 167 * s), fill=(234, 221, 255, 160))
    ad.ellipse((-56 * s, 282 * s, 166 * s, 480 * s), fill=(216, 235, 208, 150))
    ad.ellipse((536 * s, 294 * s, 718 * s, 456 * s), fill=(242, 220, 226, 135))

    mask = Image.new("L", (w, h), 0)
    md = ImageDraw.Draw(mask)
    md.rounded_rectangle(card_box, radius=24 * s, fill=255)
    clipped_alpha = ImageChops.multiply(accent_layer.getchannel("A"), mask)
    accent_layer.putalpha(clipped_alpha)
    img = Image.alpha_composite(img, accent_layer)

    draw = ImageDraw.Draw(img)
    draw.rounded_rectangle(card_box, radius=24 * s, outline="#DED6EE", width=max(2, int(1.2 * s)))

    title_font = load_font(25 * s, "bold")
    badge_font = load_font(12 * s, "semibold")
    subtitle_font = load_font(14 * s, "semibold")
    footer_font = load_font(12 * s, "regular")

    title_text = "HentaiChan"
    badge_text = "macOS 설치"
    tb = draw.textbbox((0, 0), title_text, font=title_font)
    tw = tb[2] - tb[0]
    th = tb[3] - tb[1]
    bb = draw.textbbox((0, 0), badge_text, font=badge_font)
    bw = (bb[2] - bb[0]) + 22 * s
    bh = 24 * s
    gap = 10 * s
    header_w = tw + gap + bw
    header_x = (w - header_w) // 2
    header_y = 42 * s

    draw.text((header_x, header_y - tb[1]), title_text, fill="#1D1B20", font=title_font)
    badge_x = header_x + tw + gap
    badge_y = header_y + (th - bh) // 2 + s
    draw.rounded_rectangle(
        (badge_x, badge_y, badge_x + bw, badge_y + bh),
        radius=bh // 2,
        fill="#EADDFF",
    )
    draw.text(
        (badge_x + (bw - (bb[2] - bb[0])) // 2, badge_y + (bh - (bb[3] - bb[1])) // 2 - bb[1]),
        badge_text,
        fill="#381E72",
        font=badge_font,
    )

    subtitle = "아이콘을 Applications 폴더로 끌어다 놓아 설치하세요"
    sb = draw.textbbox((0, 0), subtitle, font=subtitle_font)
    sw = sb[2] - sb[0]
    draw.text(((w - sw) // 2, 84 * s - sb[1]), subtitle, fill="#575162", font=subtitle_font)

    left_box = (82 * s, 128 * s, 268 * s, 326 * s)
    right_box = (392 * s, 128 * s, 578 * s, 326 * s)
    draw.rounded_rectangle(left_box, radius=26 * s, fill="#F0EAF9", outline="#D8CEEC", width=max(2, int(1.5 * s)))
    draw.rounded_rectangle(right_box, radius=26 * s, fill="#E9F3E5", outline="#C2DABA", width=max(2, int(1.5 * s)))

    draw.rounded_rectangle(
        (96 * s, 286 * s, 254 * s, 314 * s),
        radius=14 * s,
        fill="#E3DBF4",
    )
    draw.rounded_rectangle(
        (406 * s, 286 * s, 564 * s, 314 * s),
        radius=14 * s,
        fill="#D6E9D0",
    )

    draw_arrow_badge(draw, 330 * s, 218 * s, s)

    dot_y = 218 * s
    for dx in (-46, -34, 34, 46):
        cx = 330 * s + dx * s
        r = 2 * s
        draw.ellipse((cx - r, dot_y - r, cx + r, dot_y + r), fill="#BDB2D6")

    footer = "설치 후 Applications에서 HentaiChan을 바로 실행할 수 있습니다"
    fb = draw.textbbox((0, 0), footer, font=footer_font)
    fw = fb[2] - fb[0]
    draw.text(((w - fw) // 2, 356 * s - fb[1]), footer, fill="#736C80", font=footer_font)

    out_dir.mkdir(parents=True, exist_ok=True)
    rgb = img.convert("RGB")
    img_2x = rgb.resize((WIDTH_1X * 2, HEIGHT_1X * 2), Image.Resampling.LANCZOS)
    img_1x = rgb.resize((WIDTH_1X, HEIGHT_1X), Image.Resampling.LANCZOS)
    img_2x.save(out_dir / "dmg_background@2x.png", "PNG", optimize=True)
    img_1x.save(out_dir / "dmg_background.png", "PNG", optimize=True)


if __name__ == "__main__":
    target = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(__file__).resolve().parent
    render(target)
