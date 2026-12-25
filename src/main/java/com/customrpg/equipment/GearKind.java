package com.customrpg.equipment;

import com.customrpg.items.weapon.EffectKind.Key;

import java.util.List;

/**
 * Everything a set or an accessory can do: the numbers each kind reads, their limits, and the sentence the item shows.
 * "X% damage" is a share of one second of the wearer's own fighting; "basic attacks deal X% more" is a share of that blow.
 * What the kinds really do is in {@link com.customrpg.equipment.effect.GearEffects}.
 */
public enum GearKind {
    // ---- sets
    STROLL("不打架的時候，走路快 {speed%}。", need("speed", .02, .3)),
    LAMP("挨打後剩不到 {below%} 生命，肩上就亮起一盞燈，替你擋下 {shield%} 生命的傷害，亮 {seconds} 秒。{rest} 秒才亮一次。",
            need("below", .1, .6), need("shield", .02, .3), need("seconds", 2, 20), need("rest", 10, 300)),
    TOUGH("敵人打你，傷害少 {less%}。", need("less", .01, .2)),
    PHASE("敵人打中你的時候，有 {chance%} 的機會穿過去。那裡沒有人。", need("chance", .01, .25)),
    BLESSING("你給的治療和你收到的治療，都多 {more%}。", need("more", .01, .3)),
    VOW("放技能的時候，{range} 格內傷得最重的隊友得到一面小金盾：{shield%} 生命，{seconds} 秒。沒有隊友就給自己。每 {rest} 秒一次。",
            need("range", 4, 24), need("shield", .01, .2), need("seconds", 2, 15), need("rest", 1, 60)),
    ROOTED("燃燒、流血、中毒這些慢慢痛的，少 {less%}。", need("less", .05, .8)),
    RINGS("每少 {step%} 生命，腳邊多一圈年輪。滿十三圈就合起來，把這段時間受的傷還你 {back%}。", need("step", .01, .1), need("back", .02, .4)),
    STURDY("不太推得動：被打退少 {push%}[，敵人打你的傷害少 {less%}]。", need("push", .1, 1), may("less", .01, .15)),
    TOLL("每打中第 {every} 下就會響，周圍 {radius} 格的敵人一起受 {power%} 傷害[，{stagger} 秒站不穩]。",
            need("every", 3, 30), need("radius", 1, 7), need("power", .05, 1), may("stagger", .2, 1.5)),
    STILL("站著不動 {wait} 秒以後，敵人打你的傷害少 {less%}[。平常也不太推得動，被打退少 {push%}]。", need("wait", .5, 5), need("less", .01, .25), may("push", .1, 1)),
    STONE("{window} 秒內挨 {hits} 下，皮膚就變成石頭 {seconds} 秒：傷害少 {less%}，動手的人自己也受 {thorns%} 傷害。每 {rest} 秒一次。",
            need("hits", 2, 10), need("window", 1, 10), need("seconds", 1, 10), need("less", .05, .6), need("thorns", .02, .5), need("rest", 5, 120)),
    HEALTH("最大生命多 {more%}。", need("more", .01, .05)),
    KING("每 {rest} 秒，有一位先王站到你前面替你挨一下：那一下少 {less%}，再還對方 {power%} 傷害。", need("rest", 5, 120), need("less", .1, .95), need("power", .05, 1)),
    LEECH("普通攻擊造成的傷害，有 {share%} 變成你的生命。", need("share", .01, .2)),
    FRENZY("生命不到 {below%}，或是在夜裡，出手快 {speed%}，拉弓除外。", need("below", .1, .9), need("speed", .02, .3)),
    SPELL("技能打出去的傷害多 {more%}，慢慢燒、慢慢流的不算。", need("more", .01, .2)),
    METEOR("每放 {every} 次技能，就有一顆小隕石落在你最後打的敵人身上：{power%} 傷害，旁邊 {radius} 格六成。", need("every", 2, 12), need("power", .1, 1), need("radius", 1, 5)),
    HUNT("打精英和首領，普通攻擊的傷害多 {power%}。", need("power", .01, .3)),
    CROWD("{range} 格內每有一個敵人，普通攻擊的傷害多 {power%}，敵人打你的傷害少 {less%}。最多算 {most} 個。",
            need("range", 3, 12), need("power", .005, .1), need("less", .005, .05), need("most", 1, 8)),
    EMBERS("普通攻擊留下火星，{seconds} 秒內再燒掉 {power%} 傷害。", need("power", .02, .5), need("seconds", 1, 6)),
    WILDFIRE("著火的敵人倒下時，把火交給 {range} 格內的 {targets} 個同伴：{seconds} 秒內 {power%} 傷害。",
            need("range", 2, 10), need("targets", 1, 5), need("power", .05, 1), need("seconds", 1, 6)),
    SHIELDWORK("身上的護盾多 {more%}，也多撐 {longer%} 的時間。", need("more", .01, .4), need("longer", .05, 1)),
    MOLTEN("受的傷會熔成金子。累積到 {step%} 生命就變成一面盾，擋 {shield%} 生命，{seconds} 秒。被打破的時候噴開，周圍 {radius} 格 {power%} 傷害。每 {rest} 秒一次。",
            need("step", .03, .5), need("shield", .01, .2), need("seconds", 2, 20), need("radius", 1, 6), need("power", .05, 1), need("rest", 2, 60)),
    PIVOT("換一個目標打的時候，跑快 {speed%}，{seconds} 秒。", need("speed", .02, .3), need("seconds", 1, 10)),
    UNIFORM("打架的時候，每 {seconds} 秒換一次制服：紅的普通攻擊多 {power%} 傷害，紫的受傷少 {less%}，藍的跑快 {speed%}。腳邊的顏色會說現在是哪一件。",
            need("seconds", 3, 30), need("power", .02, .5), need("less", .02, .4), need("speed", .02, .3)),
    UNSEEN("敵人要到 {range} 格內，才會自己注意到你。", need("range", 3, 16)),
    FORGOTTEN("打倒敵人以後，其他敵人會忘記你 {seconds} 秒。這時候打出去的第一下，傷害多 {power%}。每 {rest} 秒一次。",
            need("seconds", 1, 8), need("power", .1, 2), need("rest", 3, 120)),
    // ---- accessories
    LESSON("打倒怪物的經驗多 {more%}，到 {until} 級為止。", need("more", .05, 1), need("until", 2, 60)),
    BOUNCE("摔下來的傷害少 {less%}。落地會把 {radius} 格內的敵人彈開。", need("less", .1, 1), need("radius", 1, 6)),
    PURSE("打倒怪物，有 {chance%} 的機會多一顆綠寶石[。你倒下的時候，身上的綠寶石要繳 {toll%}]。", need("chance", .02, .6), may("toll", .01, .5)),
    MIST("不打架的時候站著 {wait} 秒，霧會把你藏起來，直到你走下一步。", need("wait", 1, 10)),
    WARD("每 {rest} 秒，敵人的下一擊少 {less%} 傷害。", need("rest", 3, 60), need("less", .1, .9)),
    MEDAL("生命過半，普通攻擊的傷害多 {power%}。不到一半，敵人打你的傷害少 {less%}。", need("power", .01, .3), need("less", .01, .25)),
    WHISTLE("打倒敵人以後，跑快 {speed%}，{seconds} 秒。", need("speed", .02, .3), need("seconds", 1, 12)),
    BOTTLE("中毒和緩速提早 {sooner%} 過去。藥水多補 {more%}。", need("sooner", .1, .9), need("more", .01, .5)),
    SOULS("打倒敵人，回復 {heal%} 生命。", need("heal", .005, .1)),
    COVER("飛過來的東西，傷害少 {less%}。", need("less", .02, .5)),
    RUNNER("連續跑 {seconds} 秒以後，普通攻擊的下一擊多 {power%} 傷害，再燒掉 {fire%}。", need("seconds", 1, 8), need("power", .05, 1), need("fire", .02, .6)),
    CINDER("火的傷害少 {less%}。靠近打你的人會被燙到：{seconds} 秒內 {power%} 傷害。", need("less", .05, .9), need("power", .02, .5), need("seconds", 1, 6)),
    STOKER("打著火的敵人，普通攻擊的傷害多 {power%}。", need("power", .02, .4)),
    RANKS("{range} 格內有隊友，你和他們的普通攻擊都多 {power%} 傷害。只剩你一個，你多 {alone%}。", need("range", 4, 24), need("power", .01, .2), need("alone", .01, .3)),
    WELCOME("打還沒受傷的敵人，普通攻擊的第一下多 {power%} 傷害。", need("power", .1, 2)),
    KEY("每一場打精英或首領，他們打中你的第一下少 {less%} 傷害。", need("less", .1, .9)),
    SPROUT("挨打後剩不到 {below%} 生命就發芽：{seconds} 秒內回復 {heal%} 生命。之後休息 {rest} 秒。",
            need("below", .1, .6), need("heal", .02, .3), need("seconds", 1, 10), need("rest", 10, 300)),
    NIMBLE("地上的警告落下前半秒才走出來，接下來 {seconds} 秒，普通攻擊的傷害多 {power%}。", need("seconds", 1, 12), need("power", .05, .6)),
    DEFER("每次挨打，有 {share%} 不會馬上痛，分 {seconds} 秒慢慢還。慢慢還的那些不會要命。", need("share", .05, .5), need("seconds", 2, 10)),
    TRUCE("{wait} 秒沒有出手，就開始復原：每秒 {heal%} 生命。", need("wait", 2, 20), need("heal", .002, .05)),
    CROWN("大絕的冷卻少 {less%}。", need("less", .02, .4)),
    NIGHT_EYES("晚上和地底下，看得跟白天一樣。"),
    WELLSPRING("每秒多回復 {mana} 點魔力。", need("mana", .1, .5)),
    PLUME("摔不死：墜落沒有傷害。在空中按住蹲下，會慢慢飄下來。"),
    NIGHTBLOOM("夜裡，普通攻擊的傷害多 {power%}，打出的傷害有 {share%} 變成你的生命。", need("power", .01, .3), need("share", .01, .2)),
    STAR("打架的時候，每 {rest} 秒有一顆小星星掉在你打的敵人頭上：{power%} 傷害。", need("rest", 3, 60), need("power", .05, 1)),
    STORIES("每個打倒過的故事首領，都讓普通攻擊的傷害多 {power%}。一共有八個。", need("power", .005, .03));

    public final String text;
    public final List<Key> keys;
    GearKind(String text, Key... keys) { this.text = text; this.keys = List.of(keys); }
    private static Key need(String name, double min, double max) { return new Key(name, min, max, false); }
    private static Key may(String name, double min, double max) { return new Key(name, min, max, true); }
    /** Whether the sentence counts damage in seconds of one's own fighting, so that the reader has to know what 100% is. */
    public boolean deals() {
        return switch (this) { case TOLL, STONE, KING, METEOR, EMBERS, WILDFIRE, MOLTEN, RUNNER, CINDER, STAR -> true; default -> false; };
    }
}
