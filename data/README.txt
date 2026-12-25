《碎冠紀元》世界存檔　Minecraft Java 1.21

【安裝】
1. 先備份你原本的伺服器。
2. 把 crown_era 資料夾放進伺服器根目錄。
3. 在 server.properties 設定：
     level-name=crown_era
     gamemode=adventure      （避免玩家拆地圖；也可以改用領地插件保護）
     difficulty=normal       （和平模式不會出現怪物）
     spawn-protection=0      （不然普通玩家在出生點附近按不了按鈕、開不了門）
4. 啟動伺服器。所有玩家會出生在拾星村（495, 74, 417）。

【主線任務：二選一】
A. 裝 CustomRPG 插件（建議）
     資料包保持關閉。主線、人物、怪物和首領都由插件處理，
     crown-era-data.yml 已經包在插件裡，不用另外放。詳細步驟在專案的 docs/INSTALL.md。
B. 不裝插件，用附的資料包試玩（預設關閉，兩種不要同時開）
     開啟：/datapack enable "file/crown_quests"
     玩家輸入 /trigger quest 可重看目前任務、補發羅盤
     測試用：/function crown:admin/skip  跳過目前這一步
             /function crown:admin/reset 從頭開始
     關閉：/function crown:admin/uninstall
           /datapack disable "file/crown_quests"

【世界設定】
已關閉自然生怪、怪物破壞、火焰蔓延和作物生長（randomTickSpeed 0），死亡不掉落。
要改請用 /gamerule。世界邊界為 1536 x 1536。
第一次走到新區域時，伺服器會補算光照，可能短暫變慢。
