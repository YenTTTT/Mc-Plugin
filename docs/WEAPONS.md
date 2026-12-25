# 武器

六十八把武器都寫在 `plugins/CustomRPG/config/weapons/` 的 YAML 檔裡。一個檔案放多少把都可以，檔名隨便取，放進資料夾就會讀。
外掛自己的六個檔（`star`、`elites`、`bosses`、`guns`、`events`、`relics`）第一次啟動時會複製過去，之後以你的版本為準。

改完打 `/weapon reload`，不用重開。寫錯的那一把會跳過，其他照常；原因用中文寫在伺服器紀錄裡，會說是哪個檔、哪一把、哪一欄。

## 指令

| 指令 | 做什麼 | 權限 |
|---|---|---|
| `/weapon <代號> [玩家]` | 拿一把，或給別人一把 | `customrpg.weapon`、`customrpg.weapon.others` |
| `/weapon list [字]` | 找武器，點一下就填好指令 | `customrpg.weapon` |
| `/weapon reload` | 重讀檔案 | `customrpg.admin` |

## 玩家怎麼用

| 類別 | 普通攻擊 | 絕招 |
|---|---|---|
| 劍、斧、長槍、鐮刀、雙手長棍 | 左鍵打 | 右鍵。副手拿著盾牌、食物或藥水的話，蹲下＋右鍵 |
| 法杖（單手） | 右鍵射出光彈 | 蹲下＋右鍵 |
| 弓 | 原版拉弓，要箭 | 左鍵 |
| 火槍 | 左鍵開槍，不用彈藥 | 右鍵 |

被動效果只算有力氣的：近戰要等攻擊條回滿八成以上再揮，弓要拉滿八成以上。亂點不算，也不會累積「每第幾下」。
絕招一次打到很多人的時候，第一個吃足，其他的吃六成。

等級不夠的人拿著不會有傷害，也沒有效果。絕招要魔力，有冷卻，同一把武器的冷卻換手也不會重算。

## 一把武器的寫法

```yaml
hollow_sword:                # 代號：小寫英文、數字、底線。給出去以後不要改，物品靠它認武器
  name: 空心劍                # 最多 16 字
  about: 有時候它會自己多砍一下。不要回頭看是誰。   # 一行，或寫成清單放兩行
  category: sword
  level: 7                   # 1~60，幾級才揮得動。傷害也看它
  rarity: epic
  material: iron_sword       # 手上看起來是哪個原版物品
  glint: true                # 附魔光澤，可省
  theme: {color: '#8C8FA0', accent: '#E8ECF2', block: iron_block}   # 主色、亮色、碎片用的方塊
  effect: {type: echo, every: 4, power: 0.22}    # 被動效果，可省
  art:                       # 絕招，可省
    type: empty_copy
    name: 多砍一下
    text:
      - '你橫掃一劍。一副空盔甲從你背後走出來，照著再砍一次，比你大聲'
      - '兩劍一共 {power%} 傷害，{range} 格'
    cooldown: 10             # 秒
    mana: 10
    power: 1.0
    values: {range: 4.5}
  source: 無面斥候長          # 從哪裡來，寫在物品最下面一行
```

- `category`：`sword`、`axe`、`scythe`、`spear`、`staff`、`bow`、`firearm`、`two_hand_sword`、`two_hand_axe`、`two_hand_scythe`、`two_hand_staff`。
- `rarity`：`common`、`uncommon`、`rare`、`epic`、`legendary`、`mythic`。只決定顏色。**稀有度不會讓武器變強。**
- 普通攻擊的傷害只看類別和等級，檔案裡沒有這一欄。要調就調 `docs/BALANCE.md` 說的那張表。
- 火槍請用 `crossbow`，拿起來才像槍。長槍用 `iron_spear` 那一類。
- 文字裡的 `{power%}`、`{range}` 會換成真正的數字，加 `%` 就是百分比。改了數字，說明自己會跟著變。
- 數字 `power` 的單位是「你打一秒的傷害」。`power: 1.0` 就是多打一秒，跟著玩家變強，不用隨等級改。

## 新增一把武器

1. 在資料夾裡開一個新檔，例如 `my_weapons.yml`，抄上面那一段，換代號。
2. 從下面兩張表各挑一個 `type`，數字寫在範圍內。一個絕招可以給好幾把武器用，顏色和碎片會跟著 `theme` 換。
3. `/weapon reload`，再 `/weapon 你的代號`。

建議：效果每一下平均多一成左右（例如每 4 下多 0.4）。絕招 `power` 0.8~1.3、冷卻 10~20 秒、魔力 10~20。
單一目標吃得到全部 `power`，同時打到的其他人吃六成。

## 被動效果

| type | 名稱 | 做什麼 | 數字 |
|---|---|---|---|
| `burn` | 灼燒 | 點火：{seconds} 秒內再燒掉 {power%} 傷害，你越強火越大。每第 {burst} 發會炸成煙火，周圍 {burst-radius} 格 {burst-power%}。 | `power` 0.02~0.8、`seconds` 1~6、`burst` 2~12（可省）、`burst-power` 0.05~0.6（可省）、`burst-radius` 1~4（可省） |
| `frost` | 凍手 | 每第 {every} 下凍住目標 {seconds} 秒，多 {power%} 傷害。首領不怕冷，只會變慢。 | `every` 2~12、`seconds` 0.3~2、`power` 0.05~0.8（可省） |
| `shock` | 跳電 | 每第 {every} 下跳電，{range} 格內的另一個敵人受 {power%} 傷害。沒有別人，就電同一個。 | `every` 1~12、`power` 0.05~0.8、`range` 2~10 |
| `bleed` | 撕咬 | 撕開傷口：{seconds} 秒內流掉 {power%} 傷害，這段時間目標的治療少 {wither%}。 | `power` 0.02~0.8、`seconds` 1~6、`wither` 0.05~0.5 |
| `venom` | 餵毒 | 下毒：每層 {seconds} 秒內 {power%} 傷害，最多疊 {stacks} 層。毒會飄到 {spread} 格內的另一個敵人身上。 | `power` 0.02~0.4、`seconds` 1~6、`stacks` 1~5、`spread` 1~6（可省） |
| `leech` | 收割 | 命中回復自己 {heal%} 生命，夜裡是 {night%}。 | `heal` 0.002~0.04、`night` 0.002~0.05（可省） |
| `pierce` | 穿甲 | 無視目標 {armor%} 的防禦，每第 {every} 下直接穿過去，多 {power%} 傷害。 | `armor` 0.1~1、`every` 1~12、`power` 0.05~0.8 |
| `cleave` | 順手 | 順便帶到旁邊 {radius} 格內的 {targets} 個敵人，{power%} 傷害。 | `radius` 1~5、`targets` 1~6、`power` 0.03~0.5 |
| `backstab` | 背刺 | 從背後，或趁目標盯著別人的時候打中，多 {power%} 傷害。開槍沒有聲音。 | `power` 0.05~0.8、`silent` 1~1（可省） |
| `execute` | 收尾 | 目標剩不到 {below%} 生命的時候，每下多 {power%} 傷害。 | `below` 0.1~0.5、`power` 0.05~0.8 |
| `momentum` | 順勢 | 一直打同一個目標，每下再多 {power%}，最多疊 {stacks} 層。疊滿以後跑快 {speed%}，刀上著火，再燒掉 {fire%}。 | `power` 0.005~0.06、`stacks` 2~10、`speed` 0.05~0.3、`fire` 0.02~0.4（可省） |
| `stagger` | 敲退 | 每第 {every} 下鏘的一聲，把目標敲退，多 {power%} 傷害。 | `every` 1~12、`push` 0.1~1.2、`power` 0.03~0.8（可省）、`clang` 1~1（可省） |
| `echo` | 回聲 | 每第 {every} 下會自己再打一次，{power%} 傷害。 | `every` 2~12、`power` 0.05~0.8 |
| `guard` | 守勢 | {rest} 秒沒挨打，下一下的傷害就少 {less%}。 | `rest` 3~20、`less` 0.1~0.6 |
| `mana` | 引路 | 每第 {every} 下回復 {mana} 點魔力。 | `every` 1~12、`mana` 1~12 |
| `toll` | 餘響 | 每第 {every} 下會響，周圍 {radius} 格的敵人一起受 {power%} 傷害。 | `every` 2~20、`radius` 1~7、`power` 0.05~1 |
| `tax` | 抽稅 | 打倒敵人的時候，有 {chance%} 的機會多收一顆綠寶石。 | `chance` 0.01~0.3 |
| `hunter` | 剋星 | 對付{prey}，每下多 {power%} 傷害。 | `prey`、`power` 0.02~0.5 |
| `light` | 點燈 | 每第 {every} 下替 {range} 格內傷得最重的隊友回復 {heal%} 生命。沒寫 `range` 就只回自己 | `every` 1~12、`heal` 0.002~0.06、`range` 2~24（可省） |
| `sticky` | 黏手 | 黏住目標：慢 {slow%}，{seconds} 秒。 | `slow` 0.05~0.5、`seconds` 0.5~5 |
| `faces` | 兩面 | 每 {every} 下翻一面：紫面每下多 {power%} 傷害，藍面少受 {less%} 傷害。 | `every` 2~12、`power` 0.03~0.5、`less` 0.03~0.3 |
| `crowd` | 人來瘋 | {range} 格內每有一個敵人，每下多 {power%} 傷害，最多算 {most} 個。 | `range` 2~10、`power` 0.01~0.2、`most` 1~10 |
| `shards` | 碎冠 | 每第 {every} 下撿回一塊王冠，繞著你轉，每塊讓每下多 {power%} 傷害。湊滿 12 塊就一起砸下去，周圍 {radius} 格 {strike%}。 | `every` 1~6、`power` 0.002~0.05、`radius` 2~7、`strike` 0.2~1 |
| `fury` | 怒氣 | 自己剩的生命越少，每下傷害越多，最多多 {power%}。 | `power` 0.05~0.8 |
| `pact` | 附約 | 每第 {every} 下扣自己 {cost%} 生命，那一下多 {power%} 傷害。 | `every` 2~20、`cost` 0.005~0.1、`power` 0.1~1 |
| `trio` | 三根弦 | 每一箭換一根弦：藍的慢 {slow%}，紫的跳電 {power%}，紅的燒掉 {fire%}，都是 {seconds} 秒內的事。 | `slow` 0.05~0.5、`power` 0.05~0.8、`fire` 0.05~0.8、`seconds` 1~5 |
| `chick` | 自願上陣 | 每第 {every} 發孵出一隻很生氣的小雞，{seconds} 秒內啄掉 {power%} 傷害。 | `every` 2~12、`seconds` 2~10、`power` 0.1~1 |

`every` 是每幾下一次，`seconds` 是秒，`radius` 和 `range` 是格。`hunter` 的 `prey` 可以寫 `plants`、`undead`、`spiders`、`slimes`、`faceless`、`beasts`。
效果的傷害走觸發額度，絕招走天賦額度，所以疊再多也不會失控。

## 絕招

`values` 要寫齊表上的每一個數字，不能多也不能少。`power` 另外寫，所有絕招都有。

**首領**（`BossArts.java`、`BossVfx.java`）

| type | 現在是誰的 | 名稱 | 數字（範圍） |
|---|---|---|---|
| `empty_copy` | `hollow_sword` | 多砍一下 | `range` 2~7 |
| `rolling_stone` | `millstone_hammer` | 滾磨 | `range` 4~12 |
| `seed_rain` | `rotheart_bow` | 種子雨 | `radius` 2~5、`root` 0.5~3 |
| `young_tree` | `thirteenth_branch` | 沒人砍的樹 | `radius` 2~6、`seconds` 2~10、`less` 0~0.4、`heal` 0~0.03 |
| `great_bell` | `bell_hammer` | 大鐘當頭 | `radius` 2~6、`stun` 0~1.5 |
| `clapper_leap` | `clapper_spear` | 鐘舌亂跳 | `targets` 1~8、`range` 3~10 |
| `sentence` | `confession_scythe` | 宣判 | `more` 0~1 |
| `tomb_door` | `tomb_key_sword` | 開門 | `radius` 1.5~4 |
| `arena_leap` | `champion_greataxe` | 跳起來砍 | `range` 3~12、`radius` 2~5 |
| `standing_ovation` | `crowd_roar` | 一百隻腳 | `radius` 3~8 |
| `molten_crest` | `weeping_greatsword` | 哭牆 | `range` 5~16、`width` 2~7、`burn` 0~0.7 |
| `tipped_crucible` | `crucible_staff` | 倒過來拿 | `radius` 2~5、`seconds` 2~6 |
| `truce` | `truce_sword` | 先坐下來談 | `seconds` 2~8、`less` 0~0.4、`radius` 3~6 |
| `three_volleys` | `three_army_bow` | 總算同時到 | `radius` 2~5、`slow` 0~0.6 |
| `broken_crown` | `crown_of_none` | 碎冠 | `radius` 4~9 |
| `thirteen_lamps` | `lamp_of_thirteen` | 點名 | `radius` 3~7、`seconds` 4~10、`less` 0~0.4、`heal` 0~0.03 |

**種族遺物**（`RelicArts.java`、`RelicVfx.java`）

| type | 現在是誰的 | 名稱 | 數字（範圍） |
|---|---|---|---|
| `pan_flip` | `relic_halfling` | 翻面 | `range` 2~7、`heal` 0~0.08 |
| `shield_wall` | `relic_human` | 站在前面 | `seconds` 1~6、`steps` 1~8 |
| `leaf_arrow` | `relic_elf` | 銀葉箭 | `radius` 2~5、`range` 10~40 |
| `falling_spear` | `relic_angel` | 天上掉槍 | `radius` 2~5、`seconds` 2~6、`heal` 0~0.04 |
| `ancestors_anvil` | `relic_dwarf` | 先祖發言 | `radius` 2~5 |
| `stone_clap` | `relic_golem` | 鼓掌 | `radius` 1.5~4、`stun` 0~1.5 |
| `five_cuts` | `relic_dark_elf` | 五個方向 | `range` 3~12 |
| `ferry` | `relic_undead` | 上船 | `range` 4~14 |
| `ancestor_wolf` | `relic_beast` | 放狼 | `range` 4~14、`antiheal` 0~0.5 |
| `war_drums` | `relic_orc` | 戰鼓 | `radius` 3~6 |
| `dragon_breath` | `relic_dragon` | 借用一下 | `range` 4~12、`burn` 0~0.7 |
| `binding_contract` | `relic_demon` | 第三頁 | `cost` 0~0.3、`targets` 1~4、`range` 4~14 |
| `old_lampman` | `relic_nameless` | 陪你走一段 | `radius` 4~12、`seconds` 2~8、`heal` 0~0.04、`weaken` 0~0.3 |

**精英**（`EliteArts.java`、`EliteVfx.java`）

| type | 現在是誰的 | 名稱 | 數字（範圍） |
|---|---|---|---|
| `torn_shadow` | `lookout_dagger` | 換班 | `range` 3~12 |
| `honey_throw` | `honey_ladle` | 請你吃蜂蜜 | `radius` 1.5~4、`slow` 0~0.8、`seconds` 1~5 |
| `black_banner` | `black_flag` | 插旗 | `radius` 3~8、`seconds` 3~12、`weaken` 0~0.3、`rally` 0~0.1 |
| `eight_legs` | `mist_fang` | 八條腿 | `range` 3~12 |
| `year_rings` | `ring_staff` | 年輪 | `radius` 3~6、`heal` 0~0.06 |
| `two_faces` | `split_banner` | 兩面人 | `range` 3~7、`shield` 0~0.15 |
| `three_runs` | `foreman_pick` | 三班制 | `range` 5~16、`radius` 1.5~4 |
| `lure_lantern` | `bog_lantern_staff` | 跟著光走 | `reach` 4~10、`seconds` 1~4、`radius` 2~5 |
| `faceless_guards` | `oath_scythe` | 守陵人 | `radius` 2.5~5 |
| `siege_bolt` | `siege_crossbow` | 整根木頭 | `range` 10~40、`root` 0~3 |
| `three_leaps` | `mane_claw` | 三連撲 | `step` 1.5~5 |
| `crust_break` | `scorch_maul` | 掀地皮 | `radius` 2.5~6、`burn` 0~0.7 |
| `gold_fan` | `crucible_ladle` | 潑金 | `range` 3~8、`burn` 0~0.7、`root` 0~2 |
| `tax_bill` | `tax_sword` | 補稅通知 | `seconds` 1~5、`rate` 0~0.3、`most` 0~0.6 |
| `pointed_charge` | `colonel_sabre` | 我指，你衝 | `range` 6~18 |
| `reserved_seat` | `usher_scepter` | 請坐 | `range` 4~14 |
| `falling_gate` | `gate_greatsword` | 關門 | `seconds` 1~6 |

**火槍**（`GunArts.java`、`GunVfx.java`）

| type | 現在是誰的 | 名稱 | 數字（範圍） |
|---|---|---|---|
| `powder_jump` | `gun_scout` | 開完就跑 | `range` 4~9、`back` 0.4~1.6 |
| `both_barrels` | `gun_dwarf` | 兩根一起 | `range` 3~8 |
| `bell_bullet` | `gun_bell` | 會響的子彈 | `targets` 1~6、`range` 3~10 |
| `eight_embers` | `gun_ember` | 一次打完 | `range` 12~36 |
| `mortar` | `gun_siege` | 對空鳴槍 | `range` 12~32、`radius` 2~6 |
| `hole_in_the_world` | `gun_silent` | 沒有聲音 | `range` 16~48 |

**世界事件**（`EventArts.java`、`EventVfx.java`）

| type | 現在是誰的 | 名稱 | 數字（範圍） |
|---|---|---|---|
| `red_crescent` | `moon_scythe` | 缺的那一塊 | `range` 5~14 |
| `eclipse` | `moon_greatsword` | 滿月 | `radius` 2.5~5 |
| `small_meteor` | `star_iron_axe` | 再掉一顆 | `radius` 2~5 |
| `six_stars` | `star_iron_staff` | 六顆星星 | `range` 5~14、`seconds` 3~10 |
| `false_flag` | `false_flag_spear` | 不是我 | `seconds` 1~4、`radius` 2.5~6、`reach` 4~10 |
| `three_masks` | `mask_bow` | 三張臉 | `range` 10~30 |
| `gold_glide` | `golden_feather` | 貴氣滑翔 | `range` 4~14 |
| `big_egg` | `egg_cannon` | 大顆的 | `radius` 2~5 |

拾星村的八把一級武器（`star.yml`）本來就沒有絕招。

## 物品和舊武器

- 認武器只看物品裡的代號，不看名字。改名、附魔都沒關係。
- 說明文字在玩家打開背包、換手或上線時更新，所以改檔案以後舊的那把也會換成新說明。
- 以前版本的武器（找不到代號的）會自動換成等級相近、同類別的新武器，並告訴玩家。
- 現在這一版做的武器如果檔案壞了，物品會原樣留著，等你修好，不會被換掉。

## 給寫程式的人

全部在 `src/main/java/com/customrpg/items/weapon/`。

| 位置 | 內容 |
|---|---|
| `WeaponCatalog`、`WeaponText`、`WeaponEffect`、`WeaponArt` | 讀檔、檢查、說明文字 |
| `EffectKind` | 每種效果的名稱、說明、數字範圍 |
| `effect/WeaponEffects`、`EffectVfx` | 效果怎麼運作、長什麼樣子。`Wards` 放減傷、助攻、擋投射物 |
| `attack/` | 普通攻擊：光彈、槍、點擊 |
| `art/` | 絕招。`ArtRuntime` 是共用底子，`ArtShapes` 是共用的盔甲、鐘、旗子、盾牌、手 |
| `Clip` | 一個函式寫完一段動畫 |

**新增效果**：在 `EffectKind` 加一行，寫上名稱、說明和數字範圍；在 `WeaponEffects` 的 `switch` 加它做什麼；需要畫面就在 `EffectVfx` 加一個。

**新增絕招**：

1. 選一個檔案，例如 `EliteArts`，在建構子加 `active("my_art", this::myArt).value("radius", 2, 5);`，範圍就是 YAML 可以寫的範圍。
2. 寫 `myArt(Cast cast)`。用 `later`、`every` 排時間，用 `hit`、`strikeAround`、`sweep` 打人，打人的總和等於 `cast.power()`。沒有目標就 `return noTarget(...)`，不會扣魔力。
3. 在旁邊的 `Vfx` 檔寫動畫，時間用同一組數字。
4. 給一把武器用它，跑測試。`WeaponArtsTest` 會自己找到它，檢查傷害、朋友、模型數量、音效名稱、收尾和中斷。

看圖：`mvn test -Dtest=ArtSheetTest -Dvfx.sheets=weapon "-Dweapon.arts=hollow_sword:4,7,12,15"`，圖在 `target/vfx-sheets/weapon/`。冒號後面是第幾 tick。
