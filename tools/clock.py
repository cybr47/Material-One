"""Makes assets/clock*.bin: the outlines of the lock screen clock's digits. All of these fonts are under the SIL Open Font License, see assets/fonts.

    pip install fonttools brotli
    npm pack @fontsource-variable/google-sans-flex @fontsource-variable/fraunces @fontsource-variable/big-shoulders @fontsource-variable/grandstander
    (unpack them all into one folder, or put any other copies of the variable fonts with all of their axes there)
    python3 tools/clock.py <that folder> assets

The points of a digit are the same ones at every weight, only somewhere else. A font only has a few weights of its own and mixes the others from them, point
by point. With three of them the app can do that, too.
"""
import glob, os, struct, sys
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

CHARS = '0123456789:'
# File, font, its weights, and what else there is to set, once for every style in the file.
FONTS = [
    # The usual one, one for what's drawn from it, and the wide one. draw/Face.java has them by their place in here.
    ('clock.bin', 'google-sans-flex-latin-full-normal', (1, 400, 1000), [dict(opsz=144, slnt=0, ROND=100, wdth=w) for w in (103.5, 101, 138)]),
    ('clock_serif.bin', 'fraunces-latin-full-normal', (100, 500, 900), [dict(opsz=144, SOFT=100, WONK=0)]),
    ('clock_poster.bin', 'big-shoulders-latin-opsz-normal', (100, 500, 900), [dict(opsz=72)]),
    ('clock_casual.bin', 'grandstander-latin-wght-normal', (100, 500, 900), [{}]),
]


def cut(path):
    font = TTFont(path)
    options = subset.Options()
    options.layout_features = []
    options.hinting = False
    s = subset.Subsetter(options)
    s.populate(unicodes=[ord(c) for c in CHARS])
    s.subset(font)
    return font


def outlines(path, axes, weight):
    font = cut(path)
    named = {a.axisTag for a in font['fvar'].axes}
    font = instancer.instantiateVariableFont(font, {k: v for k, v in dict(axes, wght=weight).items() if k in named})
    glyphs, names = font['glyf'], font.getBestCmap()
    out = []
    for c in CHARS:
        glyph = glyphs[names[ord(c)]]
        points, ends, flags = glyph.getCoordinates(glyphs)
        out.append((font['hmtx'][names[ord(c)]][0], [(round(x), round(y)) for x, y in points], list(ends), [f & 1 for f in flags]))
    return out


def write(source, target, weights, styles):
    all_ = [[outlines(source, axes, weight) for weight in weights] for axes in styles]
    seven = [y for x, y in all_[0][1][7][1]]
    data = struct.pack('>HB', max(seven) - min(seven), len(styles)) + struct.pack('>%dH' % len(weights), *weights)
    for i in range(len(CHARS)):
        _, _, ends, flags = all_[0][0][i]
        assert all(o[i][2] == ends and o[i][3] == flags for style in all_ for o in style), 'the outlines of ' + CHARS[i] + ' differ'
        data += struct.pack('>BB', len(ends), len(flags)) + bytes(ends) + bytes(flags)
    for style in all_:
        for weight in style:
            for advance, points, _, _ in weight:
                data += struct.pack('>h', advance) + b''.join(struct.pack('>hh', x, y) for x, y in points)
    open(target, 'wb').write(data)
    print(os.path.basename(target), len(data), 'bytes')


def main(folder, assets):
    for file, font, weights, styles in FONTS:
        found = glob.glob(os.path.join(folder, '**', font + '.woff2'), recursive=True) or glob.glob(os.path.join(folder, '**', font + '.ttf'), recursive=True)
        write(found[0], os.path.join(assets, file), weights, styles)


main(*sys.argv[1:])
