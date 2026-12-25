package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Knows every king, insults one of them all the same, and bows where no name stands. */
final class RiddlesWalk implements PlayStage.Walk {
    /** What only this king would say, in the order of the tombs. */
    private static final List<String> BOASTS = List.of("旗子最藍", "三百圈", "只用拳頭", "沒有說過謊", "普普通通", "像地獄", "站得最高", "打一個噴嚏", "我的鼻子比", "三枚金幣", "第二頓早餐", "用不到棺材");
    private int heard;

    /** The king whose voice was heard last, or -1 when nobody has spoken since. */
    private int king(PlayStage on) {
        var chat = on.hero.chat;
        for (int i = chat.size() - 1; i >= heard; i--) for (int k = 0; k < BOASTS.size(); k++) if (chat.get(i).startsWith("黑暗裡的聲音") && chat.get(i).contains(BOASTS.get(k))) return k;
        return -1;
    }
    private static void before(PlayStage on, int king) { on.go(king % 2 == 0 ? -457.6 : -447.4, 46, king / 2 * 5 - 24.5); }

    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "riddles" -> {
                on.go(-452.5, 46, -20);
                int answered = 0;
                boolean insulted = false;
                for (int i = 0; i < 400 && on.now().equals(stage); i++) {
                    on.tick(10);
                    if (i % 12 == 11) on.slayAll();
                    int king = king(on);
                    if (king < 0) continue;
                    if (!insulted) {
                        insulted = true;
                        on.go(-452.5, 46, -19);
                        on.tick(10);
                        on.photo("voice", -452.5, 47.8, -23.5, -452.5, 48.6, -10);
                        before(on, king == 4 ? 6 : 4);
                        on.sneak();
                        on.tick(12);
                        on.photo("insult", -455.2, 47.7, king == 4 ? -12.5 : -17.5, -460, 47, king == 4 ? -9.5 : -14.5);
                        on.tick(12);
                        on.meets("a guard of the insulted king");
                        on.slayAll();
                    }
                    before(on, king);
                    on.tick(4);
                    on.sneak();
                    heard = on.hero.chat.size();
                    answered++;
                    on.go(-452.5, 46, king / 2 * 5 - 19);
                    on.tick(76);
                    double side = king % 2 == 0 ? 1 : -1;
                    if (answered == 2) on.photo("right", -453.4 - side * .5, 48, king / 2 * 5 - 22.6, -452.5 - side * 8, 47.3, king / 2 * 5 - 24.7);
                    if (answered == 4) on.photo("crowns", -452.5, 48.4, -30, -452.5, 47, -10);
                }
                assertEquals(4, answered);
            }
            case "thirteenth" -> {
                on.go(-452.5, 46, -2);
                on.seconds(6);
                on.go(-452.5, 46, 2.4);
                on.sneak();
                on.tick(36);
                on.go(-453.8, 46, .6);
                on.tick(34);
                on.photo("empty", -451.8, 47.7, 1, -452.7, 47.3, 5.2);
                on.photo("whispers", -452.5, 47.8, 2, -452.5, 48.6, -16);
                on.seconds(6);
                on.meets("the herald");
                if (!on.crowded) assertEquals(1, on.foes("tomb_herald").size());
                on.slayAll();
                on.seconds(6);
                on.go(-452.5, 46, -4);
                on.photo("rows", -452.5, 49.6, -29.5, -452.5, 46, -8);
                on.photo("thirteen", -455, 47.9, -5, -452.3, 46.6, 3.5);
                on.seconds(8);
            }
        }
    }
}
