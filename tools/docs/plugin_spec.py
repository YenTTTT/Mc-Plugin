"""把種族和天賦整理成 docs/plugin-spec.md。需要 PyYAML：python tools/docs/plugin_spec.py"""
import re
import yaml
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RESOURCES = ROOT / 'src/main/resources/config'
ORDER = 'fire dark weapon tech nature sukuna blood assassin beast bow frost storm earth light hunter necromancer chicken'.split()
NAMES = dict(fire='烈焰系', dark='暗黑系', weapon='武器系', tech='科技系', nature='自然系', sukuna='宿儺系', blood='赤血操術系', assassin='刺客系', beast='野獸系', bow='風獵者之道',
             frost='冰霜系', storm='雷霆系', earth='大地守衛系', light='聖光系', hunter='獵人・念能力', necromancer='死靈法師系', chicken='養雞大師')


def load(path): return yaml.safe_load((RESOURCES / path).read_text(encoding='utf-8'))
def plain(text): return re.sub('§.', '', text)


def main():
    races, total = load('races.yml')['races'], 0
    out = ['# 插件的種族與天賦', '', '這份總覽由 `tools/docs/plugin_spec.py` 從設定檔產生，請不要手動修改。每個天賦的完整說明和數字在 [TALENT_LIST.md](TALENT_LIST.md)。', '',
           f'## 種族（{len(races)}）', '', '每個種族有自己的成長方式、擅長的武器、一個一直有效的天性，和三個種族技能。技能帶兩個在身上，放在數字鍵 5 和 Shift＋5。說明和數字在 [RACES.md](RACES.md)。', '', '| 種族 | 家鄉 | 天性 | 種族技能（1、10、25 級） | 擅長 |', '|---|---|---|---|---|']
    kinds = dict(SWORD='劍', AXE='斧', SPEAR='長矛', BOW='弓', STAFF='法杖', SCYTHE='鐮刀', TWO_HAND_SWORD='雙手劍', TWO_HAND_AXE='雙手斧', TWO_HAND_SCYTHE='雙手鐮刀', TWO_HAND_STAFF='雙手法杖', FIREARM='槍械')
    for race in races.values():
        good = sorted(((v, kinds.get(k, k)) for k, v in race['weapon']['bonuses'].items() if v > 1), reverse=True)
        out.append(f"| {plain(race['name'])} | {race['home']} | {race['trait']['name']} | {'、'.join(skill['name'] for skill in race['skills'].values())} | {'、'.join(name for _, name in good) or '沒有特別擅長的'} |")
    body = []
    for branch in ORDER:
        file = load(f'talents/{branch}.yml'); talents = list(file['talents'].values()); total += len(talents)
        pick = lambda kind: '、'.join(t['name'] for t in talents if t['type'] == kind and 'changes' not in t)
        variants = '、'.join(f"{t['name']}（{file['talents'][t['changes']]['name']}）" for t in talents if 'changes' in t)
        body += [f"### {NAMES[branch]}", '', f"**招牌機制：{file['signature']['name']}。** " + ''.join(line.strip() for line in file['signature']['lines']), '',
                 f"- 主動：{pick('ACTIVE')}", f"- 大絕：{pick('ULTIMATE')}", f"- 被動：{pick('PASSIVE')}", f"- 變招（改變哪一招）：{variants}", '']
    out += ['', f'## 天賦（{len(ORDER)} 系，共 {total} 個）', '', '一次可以帶 5 個主動技能（數字鍵 1～4 和 F）和 1 個大絕（Shift+F）。每一系有自己的招牌機制，別系沒有。', ''] + body
    (ROOT / 'docs/plugin-spec.md').write_text('\n'.join(out).rstrip() + '\n', encoding='utf-8')
    print(len(races), 'races', total, 'talents')


if __name__ == '__main__': main()
