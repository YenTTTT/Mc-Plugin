package com.customrpg.talents;

import java.util.Set;

/** How a skill is played, in one word that players read. A word that is not here is either a new idea or a typing mistake. */
public final class Kinds {
    private Kinds() {}
    public static final Set<String> ALL = Set.of("投射", "貫穿", "掃蕩", "定點", "環身", "近身", "突進", "位移", "召喚", "佈置", "防護", "格檔", "治療", "引導", "標記", "引爆", "牽引", "束縛", "變身", "強化",
            "操控", "追獵", "嘲諷", "隱身", "節奏", "回溯", "傳送", "變形", "騎乘", "走位", "連擊", "彈跳", "蓄力", "抉擇",
            "陣形", "對決", "遁地", "鍛造", "後手", "圈地", "裁決", "舉起", "背擊", "閃避", "搶奪", "抓取", "言語");
}
