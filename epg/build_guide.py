#!/usr/bin/env python3
"""Builds one small guide (guide.xml.gz) for the channels listed in channels.json.

The full Pluto/Roku/Plex/Samsung guides cover every country and run to tens of megabytes,
which is more than a TV box handles comfortably. This keeps only our channels, renames each
one to the tvg-id the playlist uses, and writes report.txt saying what was and wasn't found.

Usage: build_guide.py OUT_DIR [--local SOURCE=PATH ...]
"""
import gzip, html, io, json, os, re, sys, urllib.request
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
SOURCES = {
    "pluto": "https://i.mjh.nz/PlutoTV/all.xml.gz",
    "roku": "https://i.mjh.nz/Roku/all.xml.gz",
    "plex": "https://i.mjh.nz/Plex/all.xml.gz",
    "samsung": "https://i.mjh.nz/SamsungTVPlus/all.xml.gz",
    "epgshare_us2": "https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz",
    "epgshare_plex": "https://epgshare01.online/epgshare01/epg_ripper_PLEX1.xml.gz",
}
UA = "opentv-custom-guide/1.0 (https://github.com/jjjwelch/opentv-custom)"


def norm(s):
    s = html.unescape(s or "").lower().replace("&", " and ").replace("+", " plus ")
    return re.sub(r"[^a-z0-9]", "", s)


def open_source(key, local):
    if key in local:
        f = open(local[key], "rb")
    else:
        req = urllib.request.Request(SOURCES[key], headers={"User-Agent": UA})
        f = io.BytesIO(urllib.request.urlopen(req, timeout=300).read())
    head = f.read(2)
    f.seek(0)
    return gzip.GzipFile(fileobj=f) if head == b"\x1f\x8b" else f


def shifted(stamp, hours):
    import datetime
    t = datetime.datetime.strptime(stamp, "%Y%m%d%H%M%S") + datetime.timedelta(hours=hours)
    return t.strftime("%Y%m%d%H%M%S")


def pick_by_name(channels, wanted, exact_only=False):
    """channels: {id: [display names]}. Returns (id, display name) or None."""
    for want in wanted:
        w = norm(want)
        exact = [(cid, dn) for cid, dns in channels.items() for dn in dns if norm(dn) == w]
        if exact:
            return exact[0]
    if exact_only:
        return None
    for want in wanted:
        w = norm(want)
        loose = [(cid, dn) for cid, dns in channels.items() for dn in dns
                 if norm(dn).startswith(w) and len(norm(dn)) - len(w) <= 8]
        if loose:
            # Prefer an East/HD feed unless West/Pacific was asked for.
            west = "west" in w or "pacific" in w
            loose.sort(key=lambda c: (("west" in norm(c[1]) or "pacific" in norm(c[1])) != west, len(c[1])))
            return loose[0]
    return None


def main():
    out_dir = sys.argv[1]
    local = dict(a.split("=", 1) for a in sys.argv[2:] if "=" in a and not a.startswith("--"))
    channels = json.load(open(os.path.join(HERE, "channels.json")))
    os.makedirs(out_dir, exist_ok=True)

    # Each channel has a main entry and optional "alts"; every candidate is looked up and the
    # one whose listings reach furthest ahead wins (Plex, for one, only publishes a day at a time).
    cands = {tid: [c] + c.get("alts", []) for tid, c in channels.items()}
    by_source = {}
    for tid, cs in cands.items():
        for i, cand in enumerate(cs):
            by_source.setdefault(cand["source"], []).append((tid, i))

    found = {}  # tid -> list of (last stop, programmes, description)
    report = []
    for key, refs in by_source.items():
        try:
            data = open_source(key, local)
            names, progs = {}, {}
            for _, el in ET.iterparse(data, events=("end",)):
                if el.tag == "channel":
                    names[el.get("id")] = [d.text or "" for d in el.findall("display-name")]
                    el.clear()
                elif el.tag == "programme":
                    progs.setdefault(el.get("channel"), []).append(
                        (el.get("stop") or "", ET.tostring(el, encoding="unicode")))
                    el.clear()
        except Exception as e:  # one broken source shouldn't sink the rest
            report.append(f"SOURCE FAILED {key}: {e}")
            continue
        for tid, i in refs:
            cand = cands[tid][i]
            name = channels[tid]["name"]
            src_id = cand.get("id")
            if "names" in cand:
                hit = pick_by_name({k: v for k, v in names.items() if k in progs}, cand["names"], cand.get("exact", False))
                src_id = hit[0] if hit else None
                if not hit:
                    close = sorted({dn for dns in names.values() for dn in dns
                                    if norm(cand["names"][0])[:4] in norm(dn)})[:12]
                    report.append(f"NO MATCH {name:<34} in {key}; similar: {close}")
                    continue
            if not src_id or src_id not in progs:
                report.append(f"MISSING  {name:<34} {key} {src_id}")
                continue
            items = progs[src_id]
            last = max(stop for stop, _ in items)
            found.setdefault(tid, []).append((last, [p for _, p in items], f"{key} {src_id}", cand))
        del names, progs

    out_channels, out_programmes = {}, []
    counts = {tid: 0 for tid in channels}
    for tid, options in found.items():
        options.sort(key=lambda o: o[0], reverse=True)
        last, items, desc, cand = options[0]
        report.append(f"matched  {channels[tid]['name']:<34} -> {desc} (until {last[:12]})")
        out_channels[tid] = channels[tid]["name"]
        shift = int(cand.get("shift_hours", channels[tid].get("shift_hours", 0)))
        for p in items:
            p = re.sub(r'channel="[^"]*"', 'channel="%s"' % html.escape(tid, quote=True), p, count=1)
            if shift:  # e.g. a West feed that airs the East schedule three hours later
                p = re.sub(r'(start|stop)="(\d{14})', lambda m: '%s="%s' % (m.group(1), shifted(m.group(2), shift)), p)
            out_programmes.append(p)
            counts[tid] += 1

    with gzip.open(os.path.join(out_dir, "guide.xml.gz"), "wt", encoding="utf-8") as g:
        g.write('<?xml version="1.0" encoding="UTF-8"?>\n<tv generator-info-name="IPTV (opentv-custom)">\n')
        for tid, name in out_channels.items():
            g.write('  <channel id="%s"><display-name>%s</display-name></channel>\n'
                    % (html.escape(tid, quote=True), html.escape(name)))
        for p in out_programmes:
            g.write("  " + p.strip() + "\n")
        g.write("</tv>\n")

    empty = [channels[t]["name"] for t, n in counts.items() if n == 0]
    summary = [f"{len(out_channels)} of {len(channels)} channels have programmes, "
               f"{len(out_programmes)} programmes in total."]
    if empty:
        summary.append("No programmes: " + ", ".join(sorted(empty)))
    with open(os.path.join(out_dir, "report.txt"), "w") as r:
        r.write("\n".join(summary + [""] + sorted(report)) + "\n")
    print("\n".join(summary))


if __name__ == "__main__":
    main()
