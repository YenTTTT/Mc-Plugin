package com.customrpg.items.weapon;

import java.util.*;

/**
 * Everything a weapon can do by itself: the numbers each kind reads, their limits, and the sentence the item shows.
 * Power is written in seconds of the wielder's own fighting, so it grows with the wielder and never with the file.
 * What the kinds really do is in {@link com.customrpg.items.weapon.effect.WeaponEffects}.
 */
public enum EffectKind {
    BURN("灼燒", "點火：{seconds} 秒內再燒掉 {power%} 傷害，你越強火越大[。每第 {burst} 發會炸成煙火，周圍 {burst-radius} 格 {burst-power%}]。",
            need("power", .02, .8), need("seconds", 1, 6), may("burst", 2, 12), may("burst-power", .05, .6), may("burst-radius", 1, 4)),
    FROST("凍手", "每第 {every} 下凍住目標 {seconds} 秒[，多 {power%} 傷害]。首領不怕冷，只會變慢。",
            need("every", 2, 12), need("seconds", .3, 2), may("power", .05, .8)),
    SHOCK("跳電", "每第 {every} 下跳電，{range} 格內的另一個敵人受 {power%} 傷害。沒有別人，就電同一個。",
            need("every", 1, 12), need("power", .05, .8), need("range", 2, 10)),
    BLEED("撕咬", "撕開傷口：{seconds} 秒內流掉 {power%} 傷害，這段時間目標的治療少 {wither%}。",
            need("power", .02, .8), need("seconds", 1, 6), need("wither", .05, .5)),
    VENOM("餵毒", "下毒：每層 {seconds} 秒內 {power%} 傷害，最多疊 {stacks} 層[。毒會飄到 {spread} 格內的另一個敵人身上]。",
            need("power", .02, .4), need("seconds", 1, 6), need("stacks", 1, 5), may("spread", 1, 6)),
    LEECH("收割", "命中回復自己 {heal%} 生命[，夜裡是 {night%}]。", need("heal", .002, .04), may("night", .002, .05)),
    PIERCE("穿甲", "無視目標 {armor%} 的防禦，每第 {every} 下直接穿過去，多 {power%} 傷害。",
            need("armor", .1, 1), need("every", 1, 12), need("power", .05, .8)),
    CLEAVE("順手", "順便帶到旁邊 {radius} 格內的 {targets} 個敵人，{power%} 傷害。",
            need("radius", 1, 5), need("targets", 1, 6), need("power", .03, .5)),
    BACKSTAB("背刺", "從背後，或趁目標盯著別人的時候打中，多 {power%} 傷害[{!silent}。開槍沒有聲音]。", need("power", .05, .8), may("silent", 1, 1)),
    EXECUTE("收尾", "目標剩不到 {below%} 生命的時候，每下多 {power%} 傷害。", need("below", .1, .5), need("power", .05, .8)),
    MOMENTUM("順勢", "一直打同一個目標，每下再多 {power%}，最多疊 {stacks} 層。疊滿以後跑快 {speed%}[，刀上著火，再燒掉 {fire%}]。",
            need("power", .005, .06), need("stacks", 2, 10), need("speed", .05, .3), may("fire", .02, .4)),
    STAGGER("敲退", "每第 {every} 下[{!clang}鏘的一聲，]把目標敲退[，多 {power%} 傷害]。",
            need("every", 1, 12), need("push", .1, 1.2), may("power", .03, .8), may("clang", 1, 1)),
    ECHO("回聲", "每第 {every} 下會自己再打一次，{power%} 傷害。", need("every", 2, 12), need("power", .05, .8)),
    GUARD("守勢", "{rest} 秒沒挨打，下一下的傷害就少 {less%}。", need("rest", 3, 20), need("less", .1, .6)),
    MANA("引路", "每第 {every} 下回復 {mana} 點魔力。", need("every", 1, 12), need("mana", 1, 12)),
    TOLL("餘響", "每第 {every} 下會響，周圍 {radius} 格的敵人一起受 {power%} 傷害。",
            need("every", 2, 20), need("radius", 1, 7), need("power", .05, 1)),
    TAX("抽稅", "打倒敵人的時候，有 {chance%} 的機會多收一顆綠寶石。", need("chance", .01, .3)),
    HUNTER("剋星", "對付{prey}，每下多 {power%} 傷害。", need("power", .02, .5)),
    LIGHT("點燈", "每第 {every} 下[替 {range} 格內傷得最重的隊友回復 {heal%} 生命，沒有隊友就回自己][{-range}回復自己 {heal%} 生命]。",
            need("every", 1, 12), need("heal", .002, .06), may("range", 2, 24)),
    STICKY("黏手", "黏住目標：慢 {slow%}，{seconds} 秒。", need("slow", .05, .5), need("seconds", .5, 5)),
    FACES("兩面", "每 {every} 下翻一面：紫面每下多 {power%} 傷害，藍面少受 {less%} 傷害。",
            need("every", 2, 12), need("power", .03, .5), need("less", .03, .3)),
    CROWD("人來瘋", "{range} 格內每有一個敵人，每下多 {power%} 傷害，最多算 {most} 個。",
            need("range", 2, 10), need("power", .01, .2), need("most", 1, 10)),
    SHARDS("碎冠", "每第 {every} 下撿回一塊王冠，繞著你轉，每塊讓每下多 {power%} 傷害。湊滿 12 塊就一起砸下去，周圍 {radius} 格 {strike%}。",
            need("every", 1, 6), need("power", .002, .05), need("radius", 2, 7), need("strike", .2, 1)),
    FURY("怒氣", "自己剩的生命越少，每下傷害越多，最多多 {power%}。", need("power", .05, .8)),
    PACT("附約", "每第 {every} 下扣自己 {cost%} 生命，那一下多 {power%} 傷害。",
            need("every", 2, 20), need("cost", .005, .1), need("power", .1, 1)),
    TRIO("三根弦", "每一箭換一根弦：藍的慢 {slow%}，紫的跳電 {power%}，紅的燒掉 {fire%}，都是 {seconds} 秒內的事。",
            need("slow", .05, .5), need("power", .05, .8), need("fire", .05, .8), need("seconds", 1, 5)),
    CHICK("自願上陣", "每第 {every} 發孵出一隻很生氣的小雞，{seconds} 秒內啄掉 {power%} 傷害。",
            need("every", 2, 12), need("seconds", 2, 10), need("power", .1, 1));

    /** One number of an effect. An optional one counts as zero when it is not written. */
    public record Key(String name, double min, double max, boolean optional) {}
    private static Key need(String name, double min, double max) { return new Key(name, min, max, false); }
    private static Key may(String name, double min, double max) { return new Key(name, min, max, true); }

    /** Pieces of the crown that SHARDS gathers before they strike. */
    public static final int CROWN = 12;
    public final String label, text;
    public final List<Key> keys;
    EffectKind(String label, String text, Key... keys) { this.label = label; this.text = text; this.keys = List.of(keys); }
}
