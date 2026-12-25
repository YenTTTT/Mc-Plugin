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

每一把武器都有絕招，拾星村的第一把就有。說明在物品上，全部的清單在 [WEAPON_ARTS.md](WEAPON_ARTS.md)。

**再按一次**：絕招放出去以後，畫面下方出現綠字，就可以用同一個按鍵再按一次，做下一件事。例如把還在空中的星星打出去、把丟出去的斧頭拉回來、叫月亮現在掉下來。這一下不花魔力，冷卻也不重算；不按也可以，第一下的傷害照樣打完。有的要挑時間，有的要挑方向。有的按了，原本的好處就提早結束，按之前先看物品說明。

**拿在手上會加屬性**：每一把武器都給兩種，寫在物品上，例如「拿在手上　力量 +6　魔法 +3」。第一種是普攻看的那一種，第二種一半。放回背包就沒有，等級不夠也沒有。絕招和接招的傷害就看這兩種加起來。
想知道現在到底會打多少，拿著它打 `/stats`。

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
  stats: [strength, magic]   # 拿在手上加哪兩種屬性，絕招也看這兩種。第一種固定是普攻看的那一種
  material: iron_sword       # 手上看起來是哪個原版物品
  glint: true                # 附魔光澤，可省
  theme: {color: '#8C8FA0', accent: '#E8ECF2', block: iron_block}   # 主色、亮色、碎片用的方塊
  effect: {type: echo, every: 4, power: 0.22}    # 被動效果，可省
  art:                       # 絕招，可省
    type: empty_copy         # 由哪一段程式演出，全部列在 WEAPON_ARTS.md 最後
    kind: 掃蕩                # 打法，最多四個字，只用來顯示
    name: 多砍一下
    text:
      - '你橫掃一劍。一副空盔甲從你背後走出來，照著再砍一次，比你大聲'
      - '兩劍一共 {power%} 傷害，{range} 格'
    cooldown: 10             # 秒
    mana: 10
    power: 1.0
    values: {range: 4.5}
    again:                   # 再按一次，可省。type 不用寫，跟著上面那一招
      kind: 強化
      name: 穿上它
      text:
        - '盔甲還站在那裡等。穿上它，{seconds} 秒少受 {less%} 傷害'
        - '穿著的時候，下一次普攻它會跟著補一刀，{power%} 傷害'
      power: 0.4
      values: {seconds: 5, less: 0.15}
  source: 無面斥候長          # 從哪裡來，寫在物品最下面一行
```

- `category`：`sword`、`axe`、`scythe`、`spear`、`staff`、`bow`、`firearm`、`two_hand_sword`、`two_hand_axe`、`two_hand_scythe`、`two_hand_staff`。
- `rarity`：`common`、`uncommon`、`rare`、`epic`、`legendary`、`mythic`。決定顏色，也讓拿在手上加的屬性每高一階多一成。**稀有度不會讓普攻變痛。**
- `stats`：可以寫 `strength`、`magic`、`agility`、`vitality`、`defense`、`spirit`。加多少由等級和稀有度決定，不用寫。整行不寫，就只給普攻看的那一種。劍、斧、長槍是力量，法杖是魔法，弓、火槍、鐮刀是敏捷。
- 普通攻擊的傷害只看類別和等級，檔案裡沒有這一欄。要調就調 `docs/BALANCE.md` 說的那張表。
- 火槍請用 `crossbow`，拿起來才像槍。長槍用 `iron_spear` 那一類。
- 文字裡的 `{power%}`、`{range}` 會換成真正的數字，加 `%` 就是百分比。改了數字，說明自己會跟著變。
- 被動效果的 `power` 以「你打一秒的傷害」為 1；絕招的 `power` 以「技能 100%」為 1，大約是它的 2.2 倍（見 [BALANCE](BALANCE.md)）。兩種都跟著玩家變強，不用隨等級改。

## 新增一把武器

1. 在資料夾裡開一個新檔，例如 `my_weapons.yml`，抄上面那一段，換代號。
2. 從下面兩張表各挑一個 `type`，數字寫在範圍內。一個絕招可以給好幾把武器用，顏色和碎片會跟著 `theme` 換。
3. `/weapon reload`，再 `/weapon 你的代號`。

建議：效果每一下平均多一成左右（例如每 4 下多 0.4）。絕招 `power` 0.8~1.3、冷卻 10~20 秒、魔力 10~20。
`again` 的 `power` 0.35~0.6。單一目標吃得到全部 `power`，同時打到的其他人吃六成。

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

每一種 `type` 現在是誰的、要寫哪些 `values`、可以寫多大，都在 [WEAPON_ARTS.md](WEAPON_ARTS.md) 最後一張表。這份清單由程式產生，跟程式真正接受的範圍一樣。

`values` 要寫齊，不能多也不能少。`power` 另外寫，所有絕招都有。`again` 整段拿掉，就是沒有「再按一次」的絕招。寫錯 `again` 只會少掉那一段，絕招本身照樣能用。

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

1. 選一個檔案，例如 `EliteArts`，在建構子加 `active("my_art", this::myArt).value("radius", 2, 5);`，範圍就是 YAML 可以寫的範圍。要「再按一次」的話再加 `second("my_art").value("reach", 4, 12);`。
2. 寫 `myArt(Cast cast)`。要讓玩家再按一次，就在可以按的時候呼叫 `then(cast, 多少 tick, rest -> …)`，`rest` 是第二段自己的威力和數字。用 `later`、`every` 排時間，用 `hit`、`strikeAround`、`sweep` 打人，打人的總和等於 `cast.power()`。沒有目標就 `return noTarget(...)`，不會扣魔力。
3. 在旁邊的 `Vfx` 檔寫動畫，時間用同一組數字。
4. 給一把武器用它，跑測試。`WeaponArtsTest` 會自己找到它，在各種時間點再按一次，檢查傷害、朋友、模型數量、音效名稱、收尾和中斷。只跑一把：`-Dweapons=hollow_sword`。

看圖：`mvn test -Dtest=ArtSheetTest -Dvfx.sheets=weapon "-Dweapon.arts=hollow_sword:4,7,12,15"`，圖在 `target/vfx-sheets/weapon/`。冒號後面是第幾 tick，加 `-Dweapon.again=12` 就在第 12 tick 再按一次。
