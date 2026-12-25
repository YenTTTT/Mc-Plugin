# 遊戲裡的《碎冠紀元》

插件會自己說完整個故事：四十步主線、三十五個人物、傳送石、封印、開場和結局。主線裡在現場玩的那十六段見 [MAIN_QUEST.md](MAIN_QUEST.md)，支線和佈告欄見 [SIDE_QUESTS.md](SIDE_QUESTS.md)，路邊遭遇和殘頁見 [ROADSIDE.md](ROADSIDE.md)，首領見 [BOSSES.md](BOSSES.md)。地圖附的資料包 `crown_quests` 會做同樣的事，插件啟動時會自動把它關掉。

## 怎麼開始

1. 把世界資料夾命名為 `crown_era`，或在 `config/config.yml` 設定 `crown.world`。
2. 開伺服器，打 `/crown status`，看到「劇情世界」就成功了。
3. 故事只在這個世界進行。其他世界不受影響。

## 改東西

所有設定都在插件裡的 `crown/` 資料夾，原始檔在 `src/main/resources/crown/`。不想重新打包的話，把要改的檔案複製到伺服器的 `plugins/CustomRPG/crown/`，插件會整份改用那一份。改完打 `/crown reload`。寫錯的那一筆會在主控台指出來。

複製出去的檔案不會跟著插件更新。更新插件後，記得比對一次。

| 想改什麼 | 檔案 | 位置 |
|---|---|---|
| 主線台詞、目標、座標、步驟順序 | `crown-era-data.yml` | 由地圖產生，請改地圖的 `src/story.py` 再重建，然後覆蓋這個檔案 |
| 每一步的獎勵、可以挑選的禮物、提示、操作教學（`lesson`） | `quests.yml` | `steps` |
| 每一步的建議等級 | `quests.yml` | `levels` |
| 主線的玩法：台詞、提示、來幾隻怪 | `plays.yml` | 寫法見 [MAIN_QUEST.md](MAIN_QUEST.md) |
| 配樂 | `music.yml` | 寫法見 [MUSIC.md](MUSIC.md) |
| 人物長相、聲音、習慣動作、閒聊、結局後的道謝 | `people.yml` | `people`，身上掛的東西在 `gear` |
| 傳送石在哪一步開通 | `story.yml` | `waystones` |
| 傳送石的圖示、票價 | `story.yml` | `waystone-icons`、`fares` |
| 重生點 | `story.yml` | `hubs` |
| 重生時的那句話，第一次倒下多說的一句 | `story.yml` | `respawn` |
| 封印說的話、封印後面的地點 | `story.yml` | `gates` |
| 無名城的捷徑 | `story.yml` | `doors` |
| 灰燼渡口的船票、台詞、靠岸位置 | `story.yml` | `ferry` |
| 開場的文字 | `story.yml` | `beginning` |
| 結局的字幕、村民的話 | `story.yml` | `ending` |
| 第十三族的名字 | `story.yml` | `thirteenth` |
| 種族基座和星碑的位置 | `story.yml` | `monuments` |
| 怪物區的等級 | `story.yml` | `areas`、`difficulty` |
| 首領 | `bosses.yml`，等級在 `story.yml` 的 `bosses` | |
| 支線、佈告欄 | `sidequests.yml` | 寫法見 [SIDE_QUESTS.md](SIDE_QUESTS.md) |
| 路邊遭遇、神雞的試煉 | `roadside.yml` | 寫法見 [ROADSIDE.md](ROADSIDE.md) |
| 十三張殘頁的文字和位置 | `lore.yml` | |
| 地城寶箱、民宅寶箱、裡面的東西 | `treasures.yml` | `dungeons`、`homes`、`milestones` |

`quests.yml`、`people.yml`、`story.yml` 的開頭或各段前面都有欄位說明。獎勵的物品寫成 `種類:代號*數量`，例如 `potion:health_crude*3`、`vanilla:bread*8`。

經驗值有測試把關：主線大約給足所需經驗的六成五。調整 `xp` 後請跑一次測試。

## 玩家會遇到什麼

**開場**。新玩家在星泉邊醒來，畫面暗三秒，一顆流星落在泉水中央的石頭上，然後出現標題和第一個提示。手腳從頭到尾都能動。每個人只播一次。創造和觀察者模式的人不會被打擾，等他切回生存或冒險才播。

**任務**。`/quest` 打開日誌，裡面有說過的故事、目前目標、距離和支線。

| 指令 | 用途 |
|---|---|
| `/quest` | 任務日誌 |
| `/quest track` | 開關追蹤 |
| `/quest panel` | 收起或打開側欄 |
| `/quest compass` | 找回星路羅盤 |
| `/quest reward` | 領還沒領的禮物 |
| `/quest help` | 操作說明：按鍵，和走過的步驟教過的事 |
| `/quest side` | 支線 |
| `/quest road` | 路邊遇過什麼 |
| `/quest pages` | 找到的殘頁 |

**在現場玩的步驟**。十六個步驟走到現場就會開始，不用另外接。側欄寫現在要做什麼，羅盤指下一個要去的地方。幾個人走到同一步，就一起玩、一起過關。走開再回來，從走到的那一段繼續。

**配樂**。`/music` 看現在播哪一首，`/music off` 關掉。音量看遊戲設定的「唱片機/音符盒」。

**說話**。從對人物按右鍵開始，到台詞說完、選項選完、禮物和商店的視窗關掉，再加 3 秒，怪物會放開你走回去，也打不到你。你先動手就失效，要再按一次右鍵才算；首領戰的場地裡一律不算。

**傳送石**。對磁石按右鍵，會打開依章節排列的清單。

- 主線走到了就會開通，自己走到石頭旁邊也會開通。
- 同一章之內免費，鄰近的章節 1 顆綠寶石，更遠 2 顆。到了才收錢。
- 傳送要站著等兩秒。走動或開打就中斷，不收錢。
- 戰鬥中、首領場地裡不能傳送，也不能傳進正在打的首領場地。

**封印**。主線第 37 步之前進不了無名城。從旁邊跳進去的人也會被請出來。打倒無名王之後，王座廳和議事廳之間會出現一盞燈，對它按右鍵就能上下。

**渡船**。老顧在北岸，徒弟小顧在南岸，一趟 1 顆綠寶石。沒錢的人自己划。

**重生**。倒下後在最近、已經開通的傳送石旁醒來。最近的一塊也超過 450 格時，改用 `hubs` 裡符合主線進度的那一座。在這個世界裡，床和重生錨不算數。

**結局**。第 40 步之後，燈伯帶玩家走進命運殿：第十三座基座刻上名字，王冠合起來一次，再散成星星，同時跑字幕。大約四十秒。中途離線的人，下次回到拾星村會從頭看一次。之後村民改說道謝的話，首領和支線照常開放。

## 管理指令

| 指令 | 用途 |
|---|---|
| `/crown status` | 看劇情世界有沒有載入 |
| `/crown reload` | 重新讀取設定 |
| `/crown quest <玩家> <1～41>` | 把玩家放到某一步，不給獎勵。41 代表主線完成 |
| `/crown scene <wake\|end> [玩家]` | 重看開場或結局 |
| `/crown way <傳送石>` | 走到某塊傳送石 |
| `/crown tp <地點>` | 走到某個據點 |
| `/crown npc <代號>` | 走到某個人面前 |
| `/crown boss <代號> [start\|stop\|1~99]` | 看首領狀態、叫醒牠、請牠回去、把血量調到幾成 |
| `/crown play <玩家> [next\|done\|again]` | 看他玩到哪一段；跳過這一段、直接過關、從頭來 |
| `/crown music <玩家> <場合\|stop>` | 放一首給他試聽 |
| `/crown side <玩家> <支線> <目標>` | 把玩家放到支線的某個目標。0 是忘記這條支線，大於目標數是直接完成 |
| `/crown road <1～37\|hen>` | 走到路邊的某個地方，並讓它重新準備好 |

玩家進度存在 `plugins/CustomRPG/crown/players/`，一人一個檔案。讀不出來的檔案不會被覆蓋，主控台會有錯誤訊息。想讓某人從頭來過，等他離線後刪掉他的檔案。

## 搬動地圖之後要檢查的座標

`story.yml` 裡這幾段是直接寫座標的：`camps`、`ways`、`monuments`、`doors`、`ferry`。傳送石、人物和封印的位置都從地圖資料讀，不用另外改。
