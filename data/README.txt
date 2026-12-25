《碎冠紀元》世界存檔　Minecraft Java 1.21

【安裝】
1. 先備份你原本的伺服器。
2. 把 crown_era 資料夾放進伺服器根目錄。
3. 在 server.properties 設定：
     level-name=crown_era
     gamemode=adventure      （避免玩家拆地圖；也可以改用領地插件保護）
     difficulty=normal       （和平模式不會出現怪物）
4. 啟動伺服器。所有玩家會出生在拾星村（495, 74, 417）。

【主線任務：二選一】
A. 用附的資料包直接玩（預設關閉）
     開啟：/datapack enable "file/crown_quests"
     玩家輸入 /trigger quest 可重看目前任務、補發羅盤
     測試用：/function crown:admin/skip  跳過目前這一步
             /function crown:admin/reset 從頭開始
     關閉：/function crown:admin/uninstall
           /datapack disable "file/crown_quests"
B. 由你自己的插件處理
     資料包保持關閉，讀 crown-era-data.yml 裡的座標、NPC、怪物區、首領和 40 步主線。

【世界設定】
已關閉自然生怪、怪物破壞、火焰蔓延和作物生長（randomTickSpeed 0），死亡不掉落。
要改請用 /gamerule。世界邊界為 1536 x 1536。
第一次走到新區域時，伺服器會補算光照，可能短暫變慢。
