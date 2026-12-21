#!/usr/bin/env python3
"""Builds the offline map and place names in app/src/main/assets/map.

Inputs (both free to use):
  npm pack world-atlas        -> countries-50m.json (Natural Earth, public domain)
  pip download geonamescache  -> cities5000.json, countries.json (GeoNames, CC BY 4.0)

Usage: build_map_data.py countries-50m.json cities5000.json countries.json OUT_DIR

world.bin   (gzip, big-endian) int rings, then per ring: int n, n x (short lon, short lat)
            int borders, then the same for each border line
            lon = short / 32767 * 180, lat = short / 32767 * 90
places.bin  (gzip) int countries, per country: UTF code, UTF name
            int n, then n x int lat*1e4, n x int lon*1e4, n x int population,
            n x short country index, n x UTF name. Biggest places first.
"""
import gzip, io, json, struct, sys


def utf(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def write(path, data):
    with open(path, "wb") as f, gzip.GzipFile(fileobj=f, mode="wb", compresslevel=9, mtime=0, filename="") as z:
        z.write(data)


def world(topo_path, out):
    t = json.load(open(topo_path))
    sx, sy = t["transform"]["scale"]
    tx, ty = t["transform"]["translate"]
    arcs = []
    for a in t["arcs"]:
        x = y = 0
        pts = []
        for d in a:
            x += d[0]
            y += d[1]
            pts.append((x * sx + tx, y * sy + ty))
        arcs.append(pts)

    def line(ids):
        pts = []
        for i in ids:
            p = arcs[i] if i >= 0 else arcs[~i][::-1]
            pts += p if not pts else p[1:]
        return pts

    def rings(g):
        if g["type"] == "Polygon":
            return g["arcs"]
        if g["type"] == "MultiPolygon":
            return [r for poly in g["arcs"] for r in poly]
        return []

    def cut(pts, keep):
        """Keeps the part of a closed ring where keep(lon) >= 0 (Sutherland-Hodgman)."""
        out = []
        for a, b in zip(pts, pts[1:] + pts[:1]):
            ka, kb = keep(a[0]), keep(b[0])
            if ka >= 0:
                out.append(a)
            if (ka >= 0) != (kb >= 0):
                f = ka / (ka - kb)
                out.append((a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f))
        return out

    def unwrap(pts):
        """Lets longitudes run past 180 so that a line never jumps across the map."""
        out = [pts[0]]
        for lon, lat in pts[1:]:
            last = out[-1][0]
            out.append((lon - 360 * round((lon - last) / 360), lat))
        return out

    def split(pts):
        """Land that crosses the date line becomes one piece on each side of the map."""
        u = unwrap(pts)
        if abs(u[-1][0] - u[0][0]) > 180:  # goes around a pole (Antarctica): close it along the bottom
            u += [(u[-1][0], -90), (u[0][0], -90)]
        out = []
        for turn in (-360, 0, 360):
            part = cut([(x + turn, y) for x, y in u], lambda x: x + 180)
            part = cut(part, lambda x: 180 - x) if part else part
            if len(part) > 2 and max(p[0] for p in part) - min(p[0] for p in part) > 1e-6:
                out.append(part)
        return out

    uses = {}
    for g in t["objects"]["countries"]["geometries"]:
        for r in rings(g):
            for i in r:
                k = i if i >= 0 else ~i
                uses[k] = uses.get(k, 0) + 1
    land = [p for g in t["objects"]["land"]["geometries"] for r in rings(g) for p in split(line(r))]
    borders = [arcs[i] for i, n in sorted(uses.items()) if n > 1]

    b = io.BytesIO()
    q = lambda v, m: max(-32767, min(32767, round(v / m * 32767)))
    for group in (land, borders):
        b.write(struct.pack(">i", len(group)))
        for pts in group:
            b.write(struct.pack(">i", len(pts)))
            for lon, lat in pts:
                b.write(struct.pack(">hh", q(lon, 180), q(lat, 90)))
    write(out + "/world.bin", b.getvalue())
    print("land rings", len(land), "borders", len(borders))


def places(cities_path, countries_path, out):
    cs = json.load(open(countries_path))
    codes = sorted(cs)
    index = {c: i for i, c in enumerate(codes)}
    rows = [c for c in json.load(open(cities_path)).values() if c["countrycode"] in index]
    rows.sort(key=lambda c: -c["population"])
    b = io.BytesIO()
    b.write(struct.pack(">i", len(codes)))
    for c in codes:
        b.write(utf(c) + utf(cs[c]["name"]))
    b.write(struct.pack(">i", len(rows)))
    for c in rows:
        b.write(struct.pack(">i", round(c["latitude"] * 1e4)))
    for c in rows:
        b.write(struct.pack(">i", round(c["longitude"] * 1e4)))
    for c in rows:
        b.write(struct.pack(">i", c["population"]))
    for c in rows:
        b.write(struct.pack(">h", index[c["countrycode"]]))
    for c in rows:
        b.write(utf(c["name"]))
    write(out + "/places.bin", b.getvalue())
    print("places", len(rows))


if __name__ == "__main__":
    topo, cities, countries, out = sys.argv[1:5]
    world(topo, out)
    places(cities, countries, out)
