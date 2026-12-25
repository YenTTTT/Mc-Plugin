# CustomRPG：碎冠紀元

Paper 1.21.11 的 MMORPG 插件，加上一張用 Python 生成的 1536 × 1536 故事地圖。玩家用原版用戶端就能玩，不用裝模組或材質包。

三百年前十二族立約鑄冠。三十年前王冠碎了，大家打到現在。玩家在拾星村的泉水邊醒來，一路走到冠都底下，去問那個名字被刮掉的人。

## 有什麼

為什麼這樣設計、哪些是替你做的決定，寫在 [CROWN_ERA_PLAN](docs/CROWN_ERA_PLAN.md)。

| | 內容 | 文件 |
|---|---|---|
| 主線 | 40 步，35 個會說話的人物，有開場和結局。其中 16 步是在現場玩的一段事，每一段玩法都不一樣 | [MAIN_QUEST](docs/MAIN_QUEST.md)、[STORY_IN_GAME](docs/STORY_IN_GAME.md) |
| 支線 | 40 條，另有 15 塊每天換內容的佈告欄 | [SIDE_QUESTS](docs/SIDE_QUESTS.md) |
| 種族 | 12 族，各有成長方式、一個天性和三個種族技能 | [RACES](docs/RACES.md) |
| 天賦 | 17 系、289 個，每一系 10 招主動、1 個大絕、3 個被動、3 個變招，有別系沒有的招牌機制和攻擊方式 | [plugin-spec](docs/plugin-spec.md)、[TALENT_LIST](docs/TALENT_LIST.md) |
| 怪物 | 71 種和 8 個首領，24 種會預警的招式，分布在 18 個怪物區 | [MOB_ABILITIES](docs/MOB_ABILITIES.md) |
| 首領 | 8 場，每一場要學不一樣的事 | [BOSSES](docs/BOSSES.md) |
| 武器 | 68 把，拿在手上加兩種屬性。每一把有自己的絕招，放出去以後還能再按一次 | [WEAPONS](docs/WEAPONS.md)、[WEAPON_ARTS](docs/WEAPON_ARTS.md) |
| 裝備 | 14 套、32 件飾品，每一件都加屬性，效果都真的會動 | [EQUIPMENT](docs/EQUIPMENT.md) |
| 合成與商店 | 196 件可以合成的裝備、10 種藥水和飲料、22 家店 | [CRAFTING_AND_SHOPS](docs/CRAFTING_AND_SHOPS.md) |
| 路邊 | 37 個地點，從祝福碑到會走路的旅人 | [ROADSIDE](docs/ROADSIDE.md) |
| 世界事件 | 8 種，全部不會改動方塊 | [WORLD_EVENTS](docs/WORLD_EVENTS.md) |
| 配樂 | 每個地方、每個首領、每段主線玩法都有曲子，全部是原版內建的 | [MUSIC](docs/MUSIC.md) |

組隊、傳送石、渡船、寶箱和強化也都在裡面。升級、屬性、選單和存檔的細節在 [CHARACTER](docs/CHARACTER.md)，傷害怎麼算在 [BALANCE](docs/BALANCE.md)。

## 安裝

照 [INSTALL](docs/INSTALL.md) 做。從舊版升級也看那一份：舊設定會自動收到旁邊，不會被刪掉。

## 玩家的操作

| 按鍵 | 做什麼 |
|---|---|
| `1`～`4`、`F` | 五個天賦技能 |
| `Shift` + `F` | 天賦大絕 |
| `5`、`Shift` + `5` | 兩個種族技能，在 `/race` 換 |
| `6`～`9` | 拿武器和物品 |
| 右鍵 | 武器絕招（法杖是蹲下 + 右鍵，弓是左鍵） |
| 同一個鍵再按一次 | 技能列出現 `▶`，或畫面下方出現綠字的時候，還有下一招。不花魔力 |

| 指令 | 做什麼 |
|---|---|
| `/menu` | 所有畫面的入口 |
| `/quest` | 任務日誌 |
| `/talent`、`/race`、`/stats`、`/equipment` | 天賦、種族、屬性、裝備 |
| `/party` | 組隊，最多 6 人。經驗平分（任務的各領各的），任務擊殺一起算 |
| `/events` | 現在哪裡有事 |
| `/rpgcraft` | 工坊：看做法、製作、升階 |
| `/skillbar` | 開關快捷技能列 |
| `/vfx` | 特效多寡、傷害數字 |
| `/music` | 配樂：現在播哪一首，`on`、`off` 開關 |

管理員指令在各自的文件裡。最常用的是 `/crown status`、`/crown quest <玩家> <步驟>`、`/crown boss <代號> start`、`/weapon <代號>` 和 `/custommob spawn <代號>`。

## 改內容

台詞、任務、數字、獎勵、武器、怪物全部寫在 YAML，不用改程式。寫錯的那一筆會跳過，主控台會用中文說是哪個檔案、哪一項、錯在哪裡。

有兩種改法：

- **改專案裡的**（`src/main/resources/`），重新打包、換上新的 jar、重開伺服器。伺服器上沒有人動過的設定檔會自動跟著更新。
- **直接改伺服器上的**（`plugins/CustomRPG/`），打重讀指令馬上看得到。改過的檔案以後不會再被新的 jar 蓋掉，新版會放在 `data/new-content/` 讓你比對（天賦檔例外，招式有增減時會備份舊檔再換新，見 [INSTALL](docs/INSTALL.md)）。`crown/` 的檔案平常包在 jar 裡，要先從專案複製一份過去。

| 想改 | 檔案 | 重讀 |
|---|---|---|
| 主線獎勵、人物、傳送石、怪物區 | `crown/*.yml` | `/crown reload` |
| 首領 | `crown/bosses.yml` | `/crown reload` |
| 主線的玩法：台詞、提示、來幾隻怪 | `crown/plays.yml` | `/crown reload` |
| 配樂 | `crown/music.yml` | `/crown reload` |
| 所有技能一起變強或變弱 | `config/config.yml` 的 `balance.skill-damage` | `/crown reload` |
| 天賦，和每一招看哪種屬性（`stats`） | `config/talents/<系>.yml` | `/talent reload` |
| 種族、天性、種族技能 | `config/races.yml` | `/race reload` |
| 怪物 | `config/mobs/*.yml` | `/custommob reload` |
| 武器 | `config/weapons/*.yml` | `/weapon reload` |
| 世界事件 | `config/world_events.yml` | `/mmorpg event reload` |
| 商店 | `config/shops.yml` | `/rpgcraft reload` |
| 套裝、飾品 | `config/equipment/*.yml` | `/equipment reload` |
| 合成、藥水 | `config/crafting.yml`、`config/potions.yml` | 重開伺服器 |

主線台詞和座標由地圖產生，請改 `src/story.py`，做法寫在 [CLAUDE.md](CLAUDE.md)。

## 建置

需要 Java 21 和 Maven。

```bash
mvn package               # 做出 target/CustomRPG-1.0.jar，順便跑完測試，大約 3 分鐘
mvn package -DskipTests   # 只改了數字、想快點試的時候
```

地圖需要 Python 3 和大約 5 GB 記憶體：

```bash
python make.py setup  # 第一次先跑
python make.py all    # 重建地圖，成品在 out/
```

技能和首領的動畫可以先在電腦上看，不用開伺服器：

```bash
mvn test -Dtest=VfxSheetTest -Dvfx.sheets=fire   # 圖片在 target/vfx-sheets/fire/
```

## 程式在哪裡

`src/main/java/com/customrpg/` 底下：

| 資料夾 | 內容 |
|---|---|
| `crown/` | 故事世界：人物、主線和它的玩法、支線、傳送、怪物區、首領、配樂、寶箱、地圖保護 |
| `talents/` | 天賦。`runtime/` 是共用的引擎，`series/<系>/` 一系一個資料夾 |
| `vfx/` | 特效引擎：形狀、動作、預算 |
| `mobs/`、`balance/` | 怪物引擎、傷害和等級的計算 |
| `items/`、`equipment/`、`crafting/` | 武器、裝備、合成 |
| `worldevent/` | 世界事件 |
| `races/`、`party/`、`hud/`、`gui/` | 種族、組隊、側欄、選單 |

地圖的 Python 程式直接放在 `src/*.py`。

想寫新的天賦系看 [TALENTS](docs/TALENTS.md)，想寫新首領看 [BOSSES](docs/BOSSES.md) 最後一節，想寫新的主線玩法看 [MAIN_QUEST](docs/MAIN_QUEST.md) 最後一節。

## 目前狀態

做到哪裡、測過什麼、還有什麼沒做好，都寫在 [PROJECT_STATUS](docs/PROJECT_STATUS.md)。
