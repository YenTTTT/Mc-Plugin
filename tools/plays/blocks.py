"""主線玩法的照片要有真的地圖當背景：把每個場地附近看得見的方塊寫成文字檔，放在 target/scenes/<步>.txt。

先跑過一次 python make.py all（要有 work/world.bin）。需要 numpy 和 PyYAML。
用法：python tools/plays/blocks.py [--world 別處的/world.bin] [步 …]
接著：mvn test -Dtest=PlaysTest -Dplays.only=7 -Dplays.photos=all -Dplays.blocks=target/scenes -Dvfx.textures=<放材質 png 的資料夾>
"""
import argparse
import re
import sys
from pathlib import Path

import numpy as np
import yaml

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'src'))
from mc import info  # noqa: E402

SIZE, HALF, DEEP = 1536, 768, 64
AROUND, HIGHEST, FARTHEST = 6, 60, 64
# 地圖是 1.21 的格式，1.21.9 以後改了名字的方塊。
RENAMED = {'chain': 'iron_chain'}
EMPTY = {'air', 'cave_air', 'light', 'barrier', 'structure_void'}
# 不是整塊的方塊後面還看得到東西。
THIN = re.compile(r'^(water|glass|.*_glass.*|.*(slab|stairs|fence|wall|door|torch|lantern|carpet|leaves|chain|bars|candle|sign|banner|flower|vine|chest|lectern|anvil|campfire|rail|head|skull|lever|ladder|button|pressure|roots|fungus|pane).*'
                  r'|short_grass|fern|snow|cobweb|.*_mushroom|dead_bush|bush|firefly_bush)(\[.*)?$')


def name(state):
    found = info(int(state))
    block, bracket, rest = (found[0] if isinstance(found, tuple) else found['n']).replace('minecraft:', '').partition('[')
    return RENAMED.get(block, block) + bracket + rest


def visible(world, plan):
    """每一塊旁邊有空隙的方塊：x, y, z, 名稱。"""
    (cx, cz), radius = plan['area']['at'], int(min(plan['area']['radius'], FARTHEST)) + AROUND
    low, high = map(int, plan['area']['height'])
    high = min(high + 4, low + HIGHEST)
    x0, y0, z0 = int(cx) - radius - 1, low - 2, int(cz) - radius - 1
    part = np.array(world[y0 + DEEP:high + 3 + DEEP, z0 + HALF:int(cz) + radius + 2 + HALF, x0 + HALF:int(cx) + radius + 2 + HALF])
    names = {int(state): name(state) for state in np.unique(part)}
    empty = np.isin(part, [s for s, n in names.items() if n.split('[')[0] in EMPTY])
    open_ = empty | np.isin(part, [s for s, n in names.items() if THIN.match(n)])
    beside = np.zeros_like(open_)
    for axis in range(3):
        ahead, behind = [slice(None)] * 3, [slice(None)] * 3
        ahead[axis], behind[axis] = slice(1, None), slice(None, -1)
        beside[tuple(ahead)] |= open_[tuple(behind)]
        beside[tuple(behind)] |= open_[tuple(ahead)]
    show = beside & ~empty
    for axis in range(3):
        edge = [slice(None)] * 3
        for end in (0, -1):
            edge[axis] = end
            show[tuple(edge)] = False
    for y, z, x in zip(*np.nonzero(show)):
        yield x + x0, y + y0, z + z0, names[int(part[y, z, x])]


def main():
    ask = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ask.add_argument('--world', type=Path, default=ROOT / 'work/world.bin')
    ask.add_argument('steps', nargs='*', type=int)
    asked = ask.parse_args()
    plays = yaml.safe_load((ROOT / 'src/main/resources/crown/plays.yml').read_text(encoding='utf-8'))['steps']
    world = np.memmap(asked.world, np.uint16, 'r', shape=(320, SIZE, SIZE))
    out = ROOT / 'target/scenes'
    out.mkdir(parents=True, exist_ok=True)
    for step in asked.steps or plays:
        lines = [f'{x} {y} {z} {block}' for x, y, z, block in visible(world, plays[step])]
        (out / f'{step}.txt').write_text('\n'.join(lines) + '\n', encoding='utf-8', newline='\n')
        print(f'第 {step} 步：{len(lines)} 塊')


if __name__ == '__main__':
    main()
