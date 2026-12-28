#!/usr/bin/env python3
#
# SPDX-FileCopyrightText: The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#
"""Writes parts/res/raw/autoeq.txt from a checkout of AutoEq (MIT).

    git clone --depth 1 https://github.com/jaakkopasanen/AutoEq
    tools/autoeq/update.py AutoEq

A line for each model of AutoEq's list of recommended results: the name, who
measured it and the gains of the 20 bands of the Dolby equalizer in tenths of
a dB around their average, separated by tabs. The bands are made as in
HeadphoneCurve.kt.
"""

import math
import re
import sys
from pathlib import Path
from urllib.parse import unquote

BANDS = (47, 141, 234, 328, 469, 656, 844, 1031, 1313, 1688, 2250, 3000, 3750,
         4688, 5813, 7125, 9000, 11250, 13875, 19688)
OUT = Path(__file__).resolve().parents[2] / 'parts/res/raw/autoeq.txt'


def bands(text):
    points = [tuple(map(float, p.split())) for p in text.split(':', 1)[1].split(';')]
    edges = [0] + [math.sqrt(a * b) for a, b in zip(BANDS, BANDS[1:])] + [math.inf]
    gains = []
    for low, high in zip(edges, edges[1:]):
        inside = [gain for freq, gain in points if low <= freq < high]
        gains.append(sum(inside) / len(inside))
    average = sum(gains) / len(gains)
    return [round((g - average) * 10) for g in gains]


def main():
    results = Path(sys.argv[1]) / 'results'
    lines = []
    for name, link in re.findall(r'^- \[(.*)\]\(\./(.*)\)$',
                                 (results / 'README.md').read_text(), re.M):
        folder = results / unquote(link)
        file = folder / f'{folder.name} GraphicEQ.txt'
        if not file.exists():
            print('No curve:', name, file=sys.stderr)
            continue
        source = unquote(link).split('/')[0]
        lines.append('\t'.join((name, source, ','.join(map(str, bands(file.read_text()))))))
    lines.sort(key=str.casefold)
    OUT.write_text('\n'.join(lines) + '\n')
    print(len(lines), 'models')


if __name__ == '__main__':
    main()
