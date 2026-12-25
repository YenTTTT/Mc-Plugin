# 怪物招式

寫在怪物檔的 `abilities:` 底下，一行一招，最多 6 招。檔案其他部分怎麼寫，看 `config/mobs/training.yml` 開頭的說明。
這份文件由程式產生（`mvn test -Dtest=AbilityListing -Dabilities.list=docs/MOB_ABILITIES.md`），名稱和範圍就是程式真正接受的。

```yaml
abilities:
  - {type: slam, every: 9, range: [0, 3.5], windup: 18, damage: 1.4, radius: 3.5, touch: fire}
```

## 每一招都有的

| 欄位 | 意思 |
|---|---|
| `type` | 招式名稱，下面表格的第一欄 |
| `every` | 幾秒用一次，1～120 |
| `range` | `[最近, 最遠]`，目標在這個距離內才會用。最遠不能超過這一招打得到的距離 |
| `windup` | 出手前警告幾刻（20 刻是 1 秒），10～60。範圍越大，需要的時間越長，這樣玩家才走得出去；寫太短會被擋下來 |
| `damage` | 整招打在一個人身上，等於它平常打幾下。最多 4 |
| `below` | 血量低於幾成才會用，不寫就是隨時 |
| `touch` | 打中之後的效果，見下表。不是每一招都能寫 |
| `radius`、`length`、`width` | 打多大：半徑、多長、多寬 |
| `shove` | 把人推多遠，0 是不推 |

地上的紅色警告就是真正會被打到的範圍，走出去就沒事。打斷它的方法：擊暈會讓還沒出手的招式取消，定身會讓需要移動的招式用不出來，減速會讓警告變長。

| `touch` | 效果 |
|---|---|
| `none` | 沒有（不寫就是它） |
| `fire` | 傷害的 35% 改成 3 秒的燃燒 |
| `poison` | 傷害的 45% 改成 4 秒的中毒 |
| `frost` | 2.5 秒走路慢 35% |
| `shadow` | 3 秒內打人少 20% 力氣 |
| `shock` | 把人彈開 |

## 二十四種招式

「自己的欄位」寫的是：名稱、可以寫的範圍，括號裡是不寫時的值。時間都是秒，距離都是格。

| 招式 | 它做什麼 | 怎麼應付 | 自己的欄位 | 常用寫法 |
|---|---|---|---|---|
| `slam` 砸地 | 舉起兩個石拳，跳起來往下砸，把身邊一圈的人打飛。 | 走出圈子。 | `radius` 2–8（3.5）<br>`shove` 0–1.2（0.5）<br>`touch` | every 9、range 0–3.5、windup 18、damage 1.4 |
| `cleave` 橫掃 | 武器往後拉，掃過前方一大片。`arc` 是角度，`cuts` 是連掃幾刀。 | 繞到背後，或退到刀長之外。 | `radius` 2.5–8（4）<br>`arc` 50–200（110）<br>`shove` 0–1.2（0.3）<br>`cuts` 1–3（1）<br>`weapon` blade／axe／claw（blade）<br>`touch` | every 7、range 0–4、windup 16、damage 1.2 |
| `lunge` 突刺 | 往後一縮，沿著一條直線衝過去，路上的人都被撞到。 | 往旁邊跨一步。 | `length` 4–14（8）<br>`width` 1.2–4（1.8）<br>`shove` 0–1.5（0.6）<br>`touch` | every 8、range 2–8、windup 16、damage 1.2 |
| `leap` 飛撲 | 蹲下，跳到你剛才站的地方，爪子先落地。 | 它起跳之後落點就不變了，這時候走開。 | `radius` 1.5–6（2.5）<br>`shove` 0–1.2（0.4）<br>`touch` | every 10、range 4–11、windup 22、damage 1.3 |
| `volley` 齊射 | 一排箭或飛刀在肩上排開，一起射出來。`count` 只能是單數，`spread` 是扇形角度。 | 站在兩支箭中間，或躲到牆後。 | `count` 3–7（5）<br>`spread` 10–120（44）<br>`speed` 8–22（14）<br>`shot` arrow／blade／rock／thorn／orb／flask（arrow）<br>`touch` | every 6、range 4–14、windup 16、damage 1 |
| `bolt` 追蹤彈 | 丟出一顆又大又慢的東西，會微微跟著你轉彎。`homing` 是轉彎的能力。 | 等它靠近再往旁邊閃，或躲到牆後。 | `speed` 5–16（8.5）<br>`homing` 0–0.08（0.05）<br>`size` 1–2.5（1.6）<br>`shot` orb／rock／thorn／blade／arrow（orb）<br>`touch` | every 8、range 4–18、windup 18、damage 1.3 |
| `mark` 落點 | 腳下出現一個跟著你走的圈。圈停住以後，天上掉下大刀（`from: sky`），或地底冒出尖刺（`from: ground`）。`count` 是連續幾個。 | 圈一停就走開。 | `radius` 1.2–5（2）<br>`count` 1–5（1）<br>`from` sky／ground（sky）<br>`touch` | every 8、range 0–14、windup 20、damage 1.2 |
| `ring` 環刃 | 刀輪從身上往外轉一圈。 | 貼著它，或站遠一點。中間和外面都安全。`inner` 是中間安全區的半徑。 | `radius` 3.5–12（6.5）<br>`inner` 1.5–8（2.6）<br>`shove` 0–1.2（0.2）<br>`touch` | every 10、range 0–6.5、windup 22、damage 1.4 |
| `quake` 裂地 | 把樁子打進地裡，裂縫沿直線衝過來。`count` 是幾條。遇到牆就停。 | 往旁邊走，或躲到牆後。 | `length` 5–16（10）<br>`width` 1.2–4（2）<br>`count` 1–3（1）<br>`touch` | every 9、range 2–10、windup 18、damage 1.3 |
| `trail` 燃燒足跡 | 有幾秒，它走過的地方會燒、會凍或會爛，每個腳印留 `stay` 秒。這段時間它照樣打人。 | 別跟在它後面走。 | `time` 3–10（5）<br>`stay` 2–6（3）<br>`touch` | every 14、range 0–14、windup 12、damage 0.9 |
| `pool` 投擲水窪 | 丟出一瓶東西，在你站的地方碎成一灘，留在地上 `stay` 秒。 | 別站在裡面。打暈它也不會讓水窪消失。 | `radius` 1.5–5（2.4）<br>`stay` 2–10（5）<br>`shot` flask／rock／orb／thorn（flask）<br>`touch` | every 11、range 3–12、windup 24、damage 1.2 |
| `breath` 吐息 | 張嘴吸氣，然後從一邊掃到另一邊。`arc` 是火柱多寬，`sweep` 是掃過的角度。 | 跑到它背後，或跟著掃的方向繞。 | `radius` 3–10（6）<br>`arc` 25–90（40）<br>`sweep` 0–140（70）<br>`time` 1–4（2）<br>`touch` | every 12、range 0–6、windup 20、damage 1.6 |
| `beam` 光束 | 射出一條會慢慢跟著你轉的光。`turn` 是每秒轉幾度。牆擋得住。 | 繞著它跑，它轉得沒你快。 | `length` 6–20（12）<br>`width` 0.8–2.5（1.2）<br>`time` 1.5–5（2.5）<br>`turn` 6–50（20）<br>`touch` | every 14、range 3–12、windup 24、damage 1.6 |
| `snare` 束縛 | 網子（`web`）、樹根（`roots`）或鎖鏈（`chains`）。還在圈裡的人 `hold` 秒內走不動，但是還能攻擊和放招。 | 走出圈子。 | `radius` 1.2–3.5（1.8）<br>`hold` 0.5–2（1.5）<br>`form` web／roots／chains（web）<br>`touch` | every 12、range 2–14、windup 18、damage 0.4 |
| `pull` 鉤拉 | 甩出鉤子，把勾到的人拉到面前咬一口。 | 往旁邊跨一步。沒勾到的話，它會愣一下。 | `length` 5–16（9）<br>`width` 1–2.5（1.4）<br>`touch` | every 11、range 4–9、windup 16、damage 1.3 |
| `guard` 舉盾 | 舉起盾慢慢逼近，從正面打它只剩一點傷害。`block` 是擋掉幾成，`arc` 是擋多寬。已經在燒、在中毒的傷害擋不掉。 | 它轉身很慢，繞到背後打。 | `time` 2–8（4）<br>`block` 0.3–0.9（0.7）<br>`arc` 60–180（130） | every 14、range 0–10、windup 8 |
| `banner` 插旗 | 插一面旗。旗子附近的怪物打得更痛、走得更快。 | 打旗子 `hits` 下，或把拿旗的打倒。 | `radius` 4–12（7）<br>`time` 6–20（12）<br>`power` 0.1–0.4（0.2）<br>`hits` 1–6（3） | every 30、range 0–16、windup 20 |
| `mend` 治療同伴 | 牽一條線到傷得最重的同伴身上，幫它補血。首領只會補到五分之一。 | 打暈它、打掉它 8% 生命，或把兩個拉開。 | `amount` 0.05–0.5（0.25）<br>`time` 1–5（3）<br>`radius` 4–14（10） | every 14、range 0–20、windup 14 |
| `call` 召喚 | 地面打開，爬出 `kind` 寫的怪物。每次 `count` 隻，同時最多 `most` 隻。叫來的怪沒有經驗和掉落，主人倒下時一起垮掉。 | 先打主人。 | `kind` 怪物 id（必填）<br>`count` 1–3（2）<br>`most` 1–6（3） | every 20、range 0–20、windup 24 |
| `blink` 閃現 | 碎成一片片，出現在你背後（`behind`）、旁邊（`beside`）或遠處（`away`，距離要 5 以上）。寫了 `damage` 的話，一出現就砍。 | 看碎片在哪裡聚起來，它晚一點才到。 | `to` behind／beside／away（behind）<br>`distance` 2–12（2.4）<br>`weapon` blade／axe／claw（blade）<br>`touch` | every 10、range 2–12、windup 12、damage 0.8 |
| `burst` 死後爆裂 | 死了以後身體鼓起來炸開；寫了 `kind` 就會裂成 `count` 隻小的。小的不會再裂一次。一隻怪物只會發生一次。 | 打死之後退開。 | `radius` 1.5–6（3）<br>`kind` 怪物 id（不填就沒有）<br>`count` 1–4（2）<br>`touch` | every 120、range 0–48、windup 24、damage 1.4 |
| `rage` 暴怒 | 血量低於 `below` 時發作一次，之後一直更快、更痛。`below` 一定要寫。 | 留著大招，一口氣收尾。 | `speed` 0.1–0.6（0.3）<br>`power` 0.1–0.6（0.25） | every 120、range 0–32、windup 20、below 0.35 |
| `steal` 偷錢 | 伸手進你的口袋摸走綠寶石，然後跳開。口袋最多裝 `most` 顆。 | 把它打倒，拿回兩倍。 | `radius` 2–4（3）<br>`most` 1–10（3）<br>`touch` | every 15、range 0–3、windup 14、damage 0.6 |
| `fade` 隱身 | 消失幾秒靠近你，只看得到眼睛和腳印，然後現身砍一刀。 | 看腳印。先打中它，它就會現形。 | `time` 3–10（5）<br>`speed` 0–0.6（0.3）<br>`radius` 2–5（3）<br>`weapon` blade／axe／claw（blade）<br>`touch` | every 16、range 3–16、windup 12、damage 1.2 |

改完打 `/custommob reload`，再用 `/custommob spawn <代號> [等級]` 叫一隻出來看。寫錯的那一隻會被跳過，後台會說錯在哪。
