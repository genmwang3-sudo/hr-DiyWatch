#!/usr/bin/env python3
"""Zero-dependency validator for Honor Watch Fit 6 (.hnt) watchface packages.

Checks ZIP structure, com.honor.watchface binary header, Protobuf layers,
value_type rules, rhine_12 hand PNG area limits, AOD safety, and optional
AOD PNG non-black pixel ratio. Also supports rewriting hdr[1] power level.
"""
import argparse
import glob
import os
import struct
import sys
import zipfile
import zlib

MAX_BIN_BYTES = 1_600_000
MAX_HAND_AREA = 51_455  # 1/4 of 410x502
SECOND_VTS = {63, 64, 154, 244, 245, 246, 247}

VT_NAMES = {
    0: "步数", 1: "卡路里", 2: "心率", 3: "中高强度", 4: "温度",
    7: "气压", 8: "海拔", 9: "电量", 15: "站立", 17: "日",
    18: "心率最高", 19: "心率最低", 20: "最高温", 21: "最低温", 26: "压力",
    51: "月(选图)", 52: "星期", 54: "电量枚举", 59: "时高位", 60: "时低位",
    61: "分高位", 62: "分低位", 63: "秒高位", 64: "秒低位", 70: "日高位",
    71: "日低位", 72: "未读消息", 92: "农历月", 93: "农历日", 94: "睡眠",
    99: "12时辰", 116: "月相(8态)", 117: "压力等级(5态)", 142: "睡眠文本",
    150: "时针比例12", 153: "分针比例", 154: "秒针比例", 157: "心率比例",
    158: "卡路里比例", 159: "站立比例", 160: "中高强度比例", 161: "步数比例",
    163: "电量比例", 169: "气压比例", 170: "海拔比例", 172: "压力比例",
    238: "距离小数", 244: "前一秒高位", 245: "前一秒低位",
    246: "前两秒高位", 247: "前两秒低位", 248: "天气28态",
}


def decode_varint(buf: bytes, i: int):
    val = 0
    shift = 0
    while True:
        b = buf[i]
        i += 1
        val |= (b & 0x7F) << shift
        if not (b & 0x80):
            return val, i
        shift += 7


def parse_pb(buf: bytes):
    i = 0
    out = []
    n = len(buf)
    while i < n:
        tag, i = decode_varint(buf, i)
        fn, wt = tag >> 3, tag & 7
        if wt == 0:
            v, i = decode_varint(buf, i)
        elif wt == 2:
            ln, i = decode_varint(buf, i)
            v = buf[i:i + ln]
            i += ln
        elif wt == 5:
            v = buf[i:i + 4]
            i += 4
        elif wt == 1:
            v = buf[i:i + 8]
            i += 8
        else:
            raise ValueError(f"Unsupported protobuf wire type {wt} at offset {i}")
        out.append((fn, wt, v))
    return out


def calc_png_non_black_ratio(path: str) -> float:
    data = open(path, "rb").read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError(f"Not a PNG file: {path}")
    pos = 8
    idat = bytearray()
    w = h = coltype = 0
    while pos < len(data):
        ln, typ = struct.unpack_from(">I4s", data, pos)
        pos += 8
        chunk = data[pos:pos + ln]
        pos += ln + 4
        if typ == b"IHDR":
            w, h, _bd, coltype = struct.unpack_from(">IIBB", chunk, 0)
        elif typ == b"IDAT":
            idat.extend(chunk)
        elif typ == b"IEND":
            break
    raw = zlib.decompress(bytes(idat))
    bpp = {2: 3, 6: 4}.get(coltype)
    if bpp is None:
        raise ValueError(f"Unsupported PNG color type {coltype}: {path}")
    stride = w * bpp
    prev = bytearray(stride)
    idx = 0
    non_black = 0
    for _y in range(h):
        ft = raw[idx]
        idx += 1
        row = bytearray(raw[idx:idx + stride])
        idx += stride
        if ft == 1:
            for i in range(bpp, stride):
                row[i] = (row[i] + row[i - bpp]) & 0xFF
        elif ft == 2:
            for i in range(stride):
                row[i] = (row[i] + prev[i]) & 0xFF
        elif ft == 3:
            for i in range(stride):
                a = row[i - bpp] if i >= bpp else 0
                row[i] = (row[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif ft == 4:
            for i in range(stride):
                a = row[i - bpp] if i >= bpp else 0
                c = prev[i - bpp] if i >= bpp else 0
                p = a + prev[i] - c
                pa, pb, pc = abs(p - a), abs(p - prev[i]), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (prev[i] if pb <= pc else c)
                row[i] = (row[i] + pr) & 0xFF
        for x in range(0, stride, bpp):
            if row[x] or row[x + 1] or row[x + 2]:
                non_black += 1
        prev = row
    return (non_black * 100.0) / (w * h)


def inspect_hnt(path: str, aod_png: str = None, verbose: bool = True):
    errors = []
    warnings = []

    if not os.path.isfile(path):
        return False, [f"File not found: {path}"], [], {}

    with zipfile.ZipFile(path, "r") as z:
        names = set(z.namelist())
        for req in ("com.honor.watchface", "description.xml", "preview/cover.jpg", "preview/icon.jpg", "preview/res.png"):
            if req not in names:
                errors.append(f"Missing ZIP entry: {req}")
        if "com.honor.watchface" not in names:
            return False, errors, warnings, {}
        b = z.read("com.honor.watchface")
        has_aod_jpg = "preview/aod.jpg" in names

    if len(b) < 16:
        return False, ["com.honor.watchface too short"], [], {}

    magic, pb_len, tbl_len, data_len, f4 = struct.unpack_from("<HHIII", b, 0)
    power_level = b[1]
    if magic != 0x0102:
        warnings.append(f"Unexpected header magic: 0x{magic:04x} (expected 0x0102)")
    if len(b) > MAX_BIN_BYTES:
        errors.append(f"com.honor.watchface too large: {len(b)} B (> {MAX_BIN_BYTES} B)")

    img_table = b[16 + pb_len:16 + pb_len + tbl_len]
    img_data = b[16 + pb_len + tbl_len:16 + pb_len + tbl_len + data_len]
    n_imgs = tbl_len // 8

    # Map image 1-based index ("001"..) -> (width, height) from gui01.bin entry header
    img_dims = {}
    for k in range(n_imgs):
        off, sz = struct.unpack_from("<II", img_table, k * 8)
        if off + 12 <= len(img_data):
            hdr = img_data[off:off + 12]
            if hdr[:4] == b"\x45\x23\x88\x88":
                iw, ih = struct.unpack_from("<HH", hdr, 4)
                img_dims[f"{k + 1:03d}"] = (iw, ih)

    pb_root = parse_pb(b[16:16 + pb_len])
    vts_active = set()
    vts_aod = set()
    count_154 = 0
    f11_hits = []
    hand_issues = []

    def inspect_layer(layer_bytes: bytes):
        nonlocal count_154
        for pfn, pwt, pv in parse_pb(layer_bytes):
            if pwt != 2:
                continue
            if pfn == 5:  # SELECTED_RES
                pf = parse_pb(pv)
                vt = next((z[2] for z in pf if z[0] == 3 and z[1] == 0), None)
                amb = next((z[2] for z in pf if z[0] == 6 and z[1] == 0), 0)
                if isinstance(vt, int):
                    (vts_aod if amb == 1 else vts_active).add(vt)
                    if vt == 154:
                        count_154 += 1
            elif pfn == 6:  # COMBINED_RES
                pf = parse_pb(pv)
                vt = next((z[2] for z in pf if z[0] == 5 and z[1] == 0), None)
                f11 = next((z[2] for z in pf if z[0] == 11 and z[1] == 0), None)
                if isinstance(vt, int):
                    vts_active.add(vt)
                if f11 == 1:
                    f11_hits.append(vt)
            elif pfn in (7, 8, 9):  # HAND_RES / ARC_RES / LINE_RES
                pf = parse_pb(pv)
                scalars = {z[0]: z[2] for z in pf if z[1] == 0}
                strs = [z[2].decode("ascii", "ignore") for z in pf if z[0] == 1 and z[1] == 2]
                # value_type is field 3 for LINE_RES / ARC_RES / HAND_RES in compiled pb
                vt = scalars.get(3)
                if isinstance(vt, int):
                    vts_active.add(vt)
                    if vt == 154:
                        count_154 += 1
                if pfn == 7 and strs:
                    for s in strs:
                        if s in img_dims:
                            iw, ih = img_dims[s]
                            if iw * ih > MAX_HAND_AREA:
                                hand_issues.append(f"A100_{s}.png ({iw}x{ih}={iw * ih} px^2 > {MAX_HAND_AREA})")

    for fn, wt, v in pb_root:
        if fn != 1 or wt != 2:
            continue
        for xfn, xwt, xv in parse_pb(v):
            if xwt != 2:
                continue
            if xfn == 5:
                inspect_layer(xv)
            elif xfn == 7:  # WIDGET container
                for wfn, wwt, wv in parse_pb(xv):
                    if wwt == 2 and wfn in (5, 7, 8):
                        for sfn, swt, sv in parse_pb(wv):
                            if swt == 2 and sfn == 5:
                                inspect_layer(sv)

    sec_in_aod = sorted(vts_aod & SECOND_VTS)
    if sec_in_aod:
        errors.append(f"AOD contains forbidden second value_type(s): {sec_in_aod}")
    if count_154 > 1:
        errors.append(f"Multiple value_type=154 layers found ({count_154} > 1)")
    if hand_issues:
        errors.append("HAND_RES exceeds rhine_12 area limit: " + ", ".join(hand_issues))
    if f11_hits:
        warnings.append(f"COMBINED_RES with f11==1 (decimal flag): {f11_hits} (verify float_data=1 is intentional)")
    if vts_aod and not has_aod_jpg:
        warnings.append("AOD layers present in binary, but preview/aod.jpg is missing")

    aod_ratio = None
    if aod_png:
        aod_ratio = calc_png_non_black_ratio(aod_png)
        if aod_ratio >= 10.0:
            errors.append(f"AOD non-black ratio {aod_ratio:.2f}% >= 10%")

    info = {
        "bin_bytes": len(b),
        "imgs": n_imgs,
        "power_level": power_level,
        "active_vts": sorted(vts_active),
        "aod_vts": sorted(vts_aod),
        "aod_ratio": aod_ratio,
        "has_aod_jpg": has_aod_jpg,
    }
    ok = len(errors) == 0
    if verbose:
        status = "PASS" if ok else "FAIL"
        name = os.path.basename(path)
        print(f"[{status}] {name} | bin={len(b) / 1024:.1f} KB | imgs={n_imgs} | hdr[1]={power_level} | aod_jpg={has_aod_jpg}")
        if vts_active:
            labeled = [f"{v}({VT_NAMES[v]})" if v in VT_NAMES else str(v) for v in sorted(vts_active)]
            print("  Active VTs:", ", ".join(labeled))
        if vts_aod:
            print("  AOD VTs:", sorted(vts_aod))
        if aod_ratio is not None:
            print(f"  AOD non-black ratio: {aod_ratio:.2f}%")
        for w in warnings:
            print("  WARN:", w)
        for e in errors:
            print("  ERROR:", e)
    return ok, errors, warnings, info


def rewrite_power_level(src_hnt: str, dst_hnt: str, level: int):
    if level not in (1, 2, 3):
        raise ValueError("power level must be 1, 2, or 3")
    with zipfile.ZipFile(src_hnt, "r") as zin, zipfile.ZipFile(dst_hnt, "w", compression=zipfile.ZIP_DEFLATED) as zout:
        for item in zin.infolist():
            data = zin.read(item.filename)
            if item.filename == "com.honor.watchface":
                ba = bytearray(data)
                ba[1] = level
                data = bytes(ba)
            zout.writestr(item, data)
    print(f"Wrote {dst_hnt} with hdr[1]={level}")


def main():
    ap = argparse.ArgumentParser(description="Verify Honor Watch Fit 6 .hnt watchface packages.")
    ap.add_argument("target", nargs="?", help="Path to a .hnt file (or directory when --all is set)")
    ap.add_argument("--all", dest="all_dir", help="Recursively verify all .hnt files under directory")
    ap.add_argument("--aod-png", help="Optional AOD preview PNG path for non-black ratio check (< 10%%)")
    ap.add_argument("--set-power-level", type=int, choices=[1, 2, 3], help="Rewrite hdr[1] power level in output .hnt")
    ap.add_argument("--out", help="Output path when using --set-power-level")
    args = ap.parse_args()

    if args.set_power_level is not None:
        if not args.target or not args.out:
            ap.error("--set-power-level requires <target.hnt> and --out <output.hnt>")
        rewrite_power_level(args.target, args.out, args.set_power_level)
        ok, _, _, _ = inspect_hnt(args.out)
        sys.exit(0 if ok else 1)

    if args.all_dir:
        files = sorted(glob.glob(os.path.join(args.all_dir, "**", "*.hnt"), recursive=True))
        if not files:
            print(f"No .hnt files found under {args.all_dir}")
            sys.exit(1)
        passed = 0
        for f in files:
            ok, _, _, _ = inspect_hnt(f)
            if ok:
                passed += 1
        print(f"\nSummary: {passed}/{len(files)} PASS")
        sys.exit(0 if passed == len(files) else 1)

    if not args.target:
        ap.error("Provide a .hnt file or --all <dir>")
    ok, _, _, _ = inspect_hnt(args.target, aod_png=args.aod_png)
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
