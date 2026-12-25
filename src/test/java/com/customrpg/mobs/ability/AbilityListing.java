package com.customrpg.mobs.ability;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Writes docs/MOB_ABILITIES.md. Names and limits come from the code, so the document cannot get out of date: mvn test -Dtest=AbilityListing -Dabilities.list=docs/MOB_ABILITIES.md */
class AbilityListing {
    private record Text(String name, String does, String answer) {}
    private static final Map<String, Text> TEXTS = new LinkedHashMap<>();
    private static void text(String type, String name, String does, String answer) { TEXTS.put(type, new Text(name, does, answer)); }
    static {
        text("slam", "砸地", "舉起兩個石拳，跳起來往下砸，把身邊一圈的人打飛。", "走出圈子。");
        text("cleave", "橫掃", "武器往後拉，掃過前方一大片。`arc` 是角度，`cuts` 是連掃幾刀。", "繞到背後，或退到刀長之外。");
        text("lunge", "突刺", "往後一縮，沿著一條直線衝過去，路上的人都被撞到。", "往旁邊跨一步。");
        text("leap", "飛撲", "蹲下，跳到你剛才站的地方，爪子先落地。", "它起跳之後落點就不變了，這時候走開。");
        text("volley", "齊射", "一排箭或飛刀在肩上排開，一起射出來。`count` 只能是單數，`spread` 是扇形角度。", "站在兩支箭中間，或躲到牆後。");
        text("bolt", "追蹤彈", "丟出一顆又大又慢的東西，會微微跟著你轉彎。`homing` 是轉彎的能力。", "等它靠近再往旁邊閃，或躲到牆後。");
        text("mark", "落點", "腳下出現一個跟著你走的圈。圈停住以後，天上掉下大刀（`from: sky`），或地底冒出尖刺（`from: ground`）。`count` 是連續幾個。", "圈一停就走開。");
        text("ring", "環刃", "刀輪從身上往外轉一圈。", "貼著它，或站遠一點。中間和外面都安全。`inner` 是中間安全區的半徑。");
        text("quake", "裂地", "把樁子打進地裡，裂縫沿直線衝過來。`count` 是幾條。遇到牆就停。", "往旁邊走，或躲到牆後。");
        text("trail", "燃燒足跡", "有幾秒，它走過的地方會燒、會凍或會爛，每個腳印留 `stay` 秒。這段時間它照樣打人。", "別跟在它後面走。");
        text("pool", "投擲水窪", "丟出一瓶東西，在你站的地方碎成一灘，留在地上 `stay` 秒。", "別站在裡面。打暈它也不會讓水窪消失。");
        text("breath", "吐息", "張嘴吸氣，然後從一邊掃到另一邊。`arc` 是火柱多寬，`sweep` 是掃過的角度。", "跑到它背後，或跟著掃的方向繞。");
        text("beam", "光束", "射出一條會慢慢跟著你轉的光。`turn` 是每秒轉幾度。牆擋得住。", "繞著它跑，它轉得沒你快。");
        text("snare", "束縛", "網子（`web`）、樹根（`roots`）或鎖鏈（`chains`）。還在圈裡的人 `hold` 秒內走不動，但是還能攻擊和放招。", "走出圈子。");
        text("pull", "鉤拉", "甩出鉤子，把勾到的人拉到面前咬一口。", "往旁邊跨一步。沒勾到的話，它會愣一下。");
        text("guard", "舉盾", "舉起盾慢慢逼近，從正面打它只剩一點傷害。`block` 是擋掉幾成，`arc` 是擋多寬。已經在燒、在中毒的傷害擋不掉。", "它轉身很慢，繞到背後打。");
        text("banner", "插旗", "插一面旗。旗子附近的怪物打得更痛、走得更快。", "打旗子 `hits` 下，或把拿旗的打倒。");
        text("mend", "治療同伴", "牽一條線到傷得最重的同伴身上，幫它補血。首領只會補到五分之一。", "打暈它、打掉它 8% 生命，或把兩個拉開。");
        text("call", "召喚", "地面打開，爬出 `kind` 寫的怪物。每次 `count` 隻，同時最多 `most` 隻。叫來的怪沒有經驗和掉落，主人倒下時一起垮掉。", "先打主人。");
        text("blink", "閃現", "碎成一片片，出現在你背後（`behind`）、旁邊（`beside`）或遠處（`away`，距離要 5 以上）。寫了 `damage` 的話，一出現就砍。", "看碎片在哪裡聚起來，它晚一點才到。");
        text("burst", "死後爆裂", "死了以後身體鼓起來炸開；寫了 `kind` 就會裂成 `count` 隻小的。小的不會再裂一次。一隻怪物只會發生一次。", "打死之後退開。");
        text("rage", "暴怒", "血量低於 `below` 時發作一次，之後一直更快、更痛。`below` 一定要寫。", "留著大招，一口氣收尾。");
        text("steal", "偷錢", "伸手進你的口袋摸走綠寶石，然後跳開。口袋最多裝 `most` 顆。", "把它打倒，拿回兩倍。");
        text("fade", "隱身", "消失幾秒靠近你，只看得到眼睛和腳印，然後現身砍一刀。", "看腳印。先打中它，它就會現形。");
    }
    @Test void everyAbilityIsExplained() {
        assertEquals(Abilities.all().stream().map(a -> a.type).collect(Collectors.toSet()), TEXTS.keySet());
        for (Ability ability : Abilities.all()) for (Key key : ability.keys) if (!Set.of("touch", "radius", "time", "length", "width", "speed", "size", "shot", "weapon", "distance", "amount", "power", "form", "shove", "to").contains(key.name())) {
            Text text = TEXTS.get(ability.type);
            assertEquals(true, (text.does + text.answer).contains("`" + key.name()), ability.type + " does not explain " + key.name());
        }
    }
    @Test @EnabledIfSystemProperty(named = "abilities.list", matches = ".+") void write() throws Exception {
        StringBuilder out = new StringBuilder("""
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
                """);
        for (Ability ability : Abilities.all()) {
            Text text = TEXTS.get(ability.type);
            Ability.Usual usual = ability.usual;
            out.append("| `").append(ability.type).append("` ").append(text.name).append(" | ").append(text.does).append(" | ").append(text.answer).append(" | ")
                    .append(ability.keys.stream().filter(key -> !key.name().equals("touch")).map(Key::text).collect(Collectors.joining("<br>"))).append(ability.keys.contains(Ability.TOUCH) ? "<br>`touch`" : "").append(" | ")
                    .append("every ").append(Key.plain(usual.every())).append("、range ").append(Key.plain(usual.near())).append("–").append(Key.plain(usual.far())).append("、windup ").append(usual.windup())
                    .append(usual.damage() > 0 ? "、damage " + Key.plain(usual.damage()) : "").append(usual.below() < 1 ? "、below " + Key.plain(usual.below()) : "").append(" |\n");
        }
        out.append("\n改完打 `/custommob reload`，再用 `/custommob spawn <代號> [等級]` 叫一隻出來看。寫錯的那一隻會被跳過，後台會說錯在哪。\n");
        Files.writeString(Path.of(System.getProperty("abilities.list")), out.toString().replace("\r\n", "\n"));
    }
}
