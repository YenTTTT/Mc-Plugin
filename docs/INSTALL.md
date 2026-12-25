# 安裝與更新

需要 Paper 1.21.11 和 Java 21。玩家用一般的 1.21.11 用戶端就能玩，不必裝模組或材質包。

## 要準備的東西

| 檔案 | 在哪裡 |
|---|---|
| 插件 | `target/CustomRPG-1.0.jar` |
| 世界 | `out/crown-era-world-1.21.zip`，解開後是 `crown_era` 資料夾 |

## 先備份

關掉伺服器，把整個伺服器資料夾複製一份。更新會改變玩家資料的格式，有備份才回得去。

## 裝上去

1. 伺服器保持關閉。
2. 用新的 jar 換掉 `plugins/CustomRPG-1.0.jar`。`plugins` 裡只能有一個 CustomRPG 的 jar。
3. 把 `crown_era` 資料夾放到伺服器根目錄，跟 `server.properties` 同一層。
4. 選一種方式載入世界：
   - **當主世界（推薦）**：在 `server.properties` 設 `level-name=crown_era`。玩家一進來就在拾星村。
   - **當另一個世界**：開伺服器後打 `/mv import crown_era normal`，再用 `/mv tp <玩家> crown_era` 或傳送門帶玩家過去。世界的名字要維持 `crown_era`，或在 `config/config.yml` 的 `crown.world` 寫上新名字。
5. 在 `server.properties` 調這幾項：

   | 設定 | 值 | 為什麼 |
   |---|---|---|
   | `spawn-protection` | `0` | 原版的出生點保護會擋住普通玩家對按鈕和門的操作，拾星村就在出生點旁邊 |
   | `difficulty` | `normal` | 和平模式沒有怪物。傷害由插件計算，難度不影響強弱 |
   | `gamemode` | `adventure` | 插件自己也會換成冒險模式，這裡一起設比較保險 |

6. 開伺服器。主控台打 `/crown status`，看到「劇情世界」就成功了。

## 舊設定會怎樣

第一次用新版啟動時，插件會把舊的內容設定（怪物、武器、任務、技能、裝備）整批搬到 `plugins/CustomRPG/data/old-content/<時間>/`，再放上新的。**東西只是搬走，沒有刪除。** 你改過的數字要自己從那裡抄回來。

玩家的等級、屬性、種族會留著。天賦換成新的十七系，舊天賦用掉的點數會退還。舊武器會在玩家碰到時換成同類的新武器，並附上說明。

老伺服器換上來時，還有幾件事要知道：

- **背包跟著世界走。** 背包和終界箱存在主世界的 `playerdata` 裡。把 `level-name` 改成 `crown_era` 以後，玩家會兩手空空地出現。想留著舊背包，就在第一次啟動前把舊世界的 `playerdata` 資料夾複製到 `crown_era` 裡。等級和天賦存在插件自己的資料夾，不受影響。
- **點數可能比現在的規則多。** 舊版給的點數會照留。想讓某個人重新算，打 `/rpg setlevel <玩家> <等級>`，點數會照新規則給。
- **第一次登入的紅字可以不管。** 主控台會出現幾行 `Tried to load unrecognized recipe … removed now`，那是原版在清掉舊配方，只會出現一次。
- **舊世界裡的隕石坑不會再復原。** 換版本之前，用舊版打 `/mmorpg event list`。還有事件在進行的話，用 `/mmorpg event stop <編號>` 收掉，再關伺服器。

## 以後再換新版

換上新的 jar，重開就好。

- **你沒有動過的設定檔**會自動換成新版。
- **你改過的設定檔**原封不動。新版也改了同一個檔案時，主控台會說是哪幾個，並把新版放在 `plugins/CustomRPG/data/new-content/`，想用再自己換過去。
- **改過的天賦檔是例外。** 那一系的招式有增減時，舊檔配不上新的招式，會直接換成新版。舊檔備份在 `plugins/CustomRPG/data/config-backups/talents/`，改過的數字要自己搬過來。
- **你自己多放的檔案**（例如 `config/mobs/my.yml`）不會動。

## 跟其他插件一起用

- **Multiverse-Core**：可以一起用。它換世界時會發遊戲模式，插件會再換回冒險模式。
- **EssentialsXSpawn**：它的重生點不會蓋過劇情世界的重生點。新玩家的第一個出生點由它決定，建議把 `/setspawn` 設在拾星村。
- **WorldGuard**：不用替劇情世界畫領地，插件自己會保護。
- **BeautyQuests、NpcPlugin、LibsDisguises、DecentHolograms**：插件已經不需要它們。沒有其他用途的話可以拿掉，啟動會快一點。BeautyQuests 也有 `/quest`。兩個都裝著時，`/quest` 是劇情的任務日誌，它的改打 `/quests`。
- **指令撞名**：插件的主要指令（`/quest`、`/party`、`/menu` 這些）被別的插件拿走時，開服完成後會自動拿回來，主控台會說是跟誰撞名。想讓別的插件用那個名字，就在伺服器的 `commands.yml` 自己設別名，插件不會動它。

## 保護地圖

劇情世界裡，只有「創造模式，而且有 `customrpg.build` 權限」的人能改方塊。管理員預設有這個權限，所以修地圖時先切到創造模式。其他人一律是冒險模式，離開這個世界會換回生存。

不想要保護的話，把 `config/config.yml` 的 `crown.protect-map` 改成 `false`，再打 `/crown reload`。

## 玩家互打

劇情世界預設不能互相攻擊。想開放的話，把 `config/config.yml` 的 `crown.pvp` 改成 `true`，再打 `/crown reload`。打開以後，城鎮裡和同隊的人仍然打不到彼此。

## 更新以後常用的檢查

| 指令 | 看什麼 |
|---|---|
| `/crown status` | 世界、人物、怪物區有沒有讀進來 |
| `/weapon list` | 武器有沒有寫錯的 |
| `/crown quest <玩家> <步驟>` | 把測試帳號放到某一步，直接試那一段 |
| `/crown boss <代號> start` | 叫醒首領 |

設定檔寫錯時，插件會跳過那一筆，並在主控台用中文說是哪個檔案、哪一項、錯在哪裡。整個檔案都讀不懂的話，它會先沿用原本的設定；剛開機就讀不懂，會先用插件自帶的那一份，你的檔案不會被蓋掉。
