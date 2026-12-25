# 《碎冠紀元》Minecraft Java 1.21 MMORPG：地圖與插件

這個專案有兩半：Python 程式（`make.py`、`src/*.py`）生成整張地圖、主線任務資料和可選的資料包；Paper 插件 CustomRPG（Java，`src/main`）負責遊戲裡的一切。
以下是從先前對話整理過來的背景，請當作已知情況。對使用者一律用繁體中文回覆。

## 使用者已經決定的事
- 插件 CustomRPG 就在這個專案裡，玩家可以選種族和天賦。完整清單在 `docs/plugin-spec.md`（由程式產生，不要手改），之後可能再調整。
- 伺服器是 Paper 1.21.11，地圖存檔是 1.21 格式，第一次載入時會自動升級。
- 怪物、物品、武器、技能照這張地圖和劇情重新規劃過；天賦技能要著重特效動畫，每一系都要有獨特的攻擊方式。
- 劇情風格：種族戰爭加經典冒險。
- 所有種族都從同一座新手村出生。出村後沿路遇到村莊、城堡、野外副本，由主線帶著慢慢推進，最後打最終首領。
- 任務、NPC、怪物由插件處理，地圖提供場景和座標資料。

## 我替使用者做的選擇（可以改）
- 多做了一份主線資料包 `crown_quests`，放在存檔裡但預設關閉，讓地圖不靠插件也能試玩。插件啟動時會確認它是關著的。
- 種族基座多留 4 個空位，天賦星碑多留 3 個空位。
- 宿儺系、念能力這些取自其他作品的天賦，只在星碑上寫名稱，不放原作角色或場景。
- 資料包裡的怪物和首領強度照原版裝備估算。插件用自己的數值，公式在 `docs/BALANCE.md`。
- 插件內容的設計和替使用者做的決定寫在 `docs/CROWN_ERA_PLAN.md`。

## 目前狀態
- 地圖第一版已交付：世界存檔 zip、`crown-era-data.yml`、路線圖、預覽圖。
- 插件在 2026-12 照劇情全面重做完成。做到哪、測過什麼、哪裡還不夠好，都在 `docs/PROJECT_STATUS.md`，接手先看那一頁。
- 地圖和插件一起在真正的 Paper 1.21.11 伺服器上用假玩家跑過。**還沒有人用真正的客戶端玩過。**
- 下一步：使用者實測後回報，再修正。

## 劇情（含結局）
- 三百年前十二族立約鑄冠。真相是立約的有十三族，王冠是用第十三族的命鑄成的，他們連同都城被封在冠都地下，名字被刮掉。
- 三十年前王冠碎裂，是地底的「無名王」從裡面撞開的。各族的王都知道內情，卻互相指控，打了三十年。
- 碎冠那晚的流星讓人覺醒天賦，所以任何種族都可能得到任何一系。
- 拾星村的村長「燈伯」撿到十二族的孤兒並養大。結局揭曉：他是第十三族最後一人，也是無名王的弟弟。
- 敵人「無面者」是沒有身體的盔甲，混在三個同盟裡挑撥戰爭。
- 同盟：曙光（人類、精靈、天使族、半身人）、深岩（矮人、魔像族、暗精靈、不死族）、赤焰（獸裔、獸人、龍裔、惡魔族）。
- 台詞風格：短句、口語、帶一點冷幽默，不要說教。

## 主線路線
拾星村 → 老磨坊(副本) → 暖爐丘 → 王盾城 → 旅人驛站 → 銀葉林 → 枯王樹(副本) → 曦光天庭 → 霜鏡橋(戰場)
→ 鐵砧堡 → 沉鐘礦坑(副本) → 靜石原 → 月蝕幽林 → 長眠沼 → 長眠王陵(副本) → 灰燼渡口(戰場)
→ 群嘯叢林 → 血岩寨(含鬥技場副本) → 燼鱗火山 → 龍骨鍛場(副本) → 焦獄裂谷 → 斷盟平原(戰場) → 冠都 → 無名城(最終副本)
隱藏地點：金雞聖殿，在東南外海小島，要游泳或搭船。

## 檔案
| 檔案 | 內容 |
|---|---|
| `make.py` | 所有建置指令的入口 |
| `src/story.py` | 劇情：40 步主線、NPC 名稱與台詞、怪物區、首領數值、傳送石解鎖條件 |
| `src/pack.py` | 產生資料包（指令、怪物裝備、首領技能、獎勵） |
| `src/yamlout.py` | 產生給插件讀的 YAML |
| `src/terrain.py` | 高度圖、區域、河流、道路、各據點位置 `SITES` |
| `src/base.py` | 把地形填成方塊，種樹和植物，設定生態域 |
| `src/trees.py` | 樹、蘑菇、岩石樣板 |
| `src/s1.py` | 第一章建築；種族基座 `RACE/RSK/RBLK` 和天賦星碑 `TAL` 也在這裡 |
| `src/s2.py` / `s3.py` | 第二章 / 第三章建築 |
| `src/s4.py` | 冠都、無名城、金雞聖殿 |
| `src/s5.py` | 路燈、路標、傳送石、路旁小景點、野外怪物區 |
| `src/lib.py` | 建築工具：房屋、塔、城牆、屋頂、地下城挖掘 `Dig`、氣泡電梯 |
| `src/mc.py` | 方塊狀態、世界陣列、座標框架 `Fr`、柵欄與樓梯連接 |
| `src/export.py` | 寫成 1.21 存檔（DataVersion 3953）、level.dat、遊戲規則 |
| `src/check.py` `sim.py` `validate.py` | 走路可達性、主線流程重播、指令語法檢查 |
| `data/` | 方塊資料、README 樣板、世界圖示 |
| `out/` `work/` | 產物與暫存，可以整個刪掉重建 |

插件那一半：

| 位置 | 內容 |
|---|---|
| `src/main/java/com/customrpg/` | 程式。各資料夾的分工見 `README.md` |
| `src/main/resources/crown/` | 故事的資料：`crown-era-data.yml` 由 `src/yamlout.py` 產生，不要手改；其他是手寫的 |
| `src/main/resources/config/` | 怪物、武器、裝備、天賦、商店、事件的資料 |
| `src/test/` | 測試。每個資料檔都有測試把關，代號寫錯會直接失敗 |
| `docs/` | 說明文件。`TALENT_LIST.md`、`plugin-spec.md` 和 `MOB_ABILITIES.md` 由程式產生 |

## 指令
```
python make.py setup     第一次先跑，安裝套件
python make.py all       全部重建（約 1.5 分鐘，需要約 5 GB 可用記憶體）
python make.py build     改了建築時用，沿用既有地形
python make.py quests    只改 story.py 或 pack.py 時用，重做資料包與 YAML 並打包
python make.py check     只跑檢查
python make.py shot X Y Z LX LY LZ [視角]   輸出預覽圖 out/shot.png
```
- 預覽圖要先執行 `npm install`（下載約 365 MB 的材質，只供本機預覽，不要放進成品）。
- `build` 和 `quests` 需要先跑過一次 `all`。
- 檢查程式需要 C 編譯器，沒有 gcc 時會自動用 `ziglang` 套件。
- 固定亂數種子：程式沒改的話，重建結果會一模一樣。

插件：
```
mvn package              編譯、跑完測試、做出 target/CustomRPG-1.0.jar。第一次需要網路
mvn test -Dtest=VfxSheetTest -Dvfx.sheets=fire              把一系天賦的動畫畫成圖，放在 target/vfx-sheets/
mvn test -Dtest=TalentListing -Dtalents.list=docs/TALENT_LIST.md        重做天賦清單
mvn test -Dtest=AbilityListing -Dabilities.list=docs/MOB_ABILITIES.md   重做怪物招式清單
python tools/docs/plugin_spec.py                             重做 docs/plugin-spec.md
```
- 不要用 `mvn clean`：`target/` 裡有使用者自己的筆記和紀錄。要重來的話只刪 `target/classes` 和 `target/test-classes`；刪掉或改名資源檔以後也要這樣做，不然舊檔還會包進 jar。
- 數測試數量之前先刪掉 `target/surefire-reports`，不然會把舊報告一起算進去。
- 改了 `src/story.py` 再跑 `make.py quests`，插件的 `crown-era-data.yml` 會一起更新，然後要重新打包插件。

## 常見修改
- **改台詞、任務順序、首領數值**：`src/story.py`，再跑 `quests`。任務步數有變時，要一起檢查 `WAYQ`、`pack.py` 的 `REW` 和 `hub`（都用步數當索引），以及 `yamlout.py` 裡寫死的第 37 步。
- **新增種族或天賦**：在 `src/s1.py` 的 `RACE/RSK/RCOL/RBLK` 或 `TAL` 後面加一筆，會自動用掉空位（上限 16 族、20 系）；種族另外要在 `yamlout.py` 的 `RID` 加英文代號。再跑 `build`。冠都的 12 張王座跟劇情綁定，不會跟著變。插件那邊：種族在 `config/races.yml`，天賦一系一個檔案 `config/talents/<系>.yml`，寫法見 `docs/TALENTS.md`。
- **改插件的內容**（怪物、武器、裝備、商店、首領、支線）：大多只要改 YAML，哪個檔案管什麼見 `README.md` 的「改內容」。伺服器上沒人動過的設定檔會跟著新的 jar 更新，改過的不會（`config/ContentFiles.java`）。
- **搬動據點**：改 `terrain.py` 的 `SITES` 和 `ROUTE`，同時改對應建築函式裡的中心座標，再跑 `all`。
- **搬動 NPC**：建築檔裡的 `F.pt('npc.xxx', x, y, z, 面向)`，座標是該據點的相對座標。

## 程式慣例
- 世界座標 x 東、z 南，範圍 -768 到 767。海平面 y=62。
- `Fr(x,y,z,r)` 是局部座標框架：x 右、y 上、z 朝觀看者，r 是順時針 90 度的次數。y=0 是地面方塊，玩家站在 y=1。
- 房屋的門在局部座標的南側，用 `lot(中心x, 中心z, 寬, 深, 門朝向)` 取得框架。
- `Dig` 先收集空氣格再鋪牆面，所以兩個空間不能重疊在不同高度，否則地板會消失。地下城要低於地表，否則會印出 `shell above ground`（矮人大殿和礦坑入口的警告是正常的）。
- 用 `light` 方塊補足室內亮度。離開地下城用氣泡柱電梯，只能往上。
- `W.pts` 放命名地點，`W.mob` 放怪物生成點，存檔時會自動移到最近的可站立位置。

## 已知限制
- 資料包有三份語法：`data`（1.21、1.21.1）、`v57`（1.21.2 到 1.21.4）、`v71`（1.21.5 以後）。只有第一份通過語法檢查，後兩份是照版本差異推出來的。
- 存檔沒有寫入光照資料，玩家第一次走到新區域時由伺服器補算。
- 世界關閉了自然生怪和隨機刻（randomTickSpeed 0），作物不會長、草不會蔓延。
- 資料包只在主世界（overworld）作用。
- 插件的動畫只用原版的展示實體和粒子，玩家不用裝東西；聲音和畫面還沒有人在客戶端確認過。
