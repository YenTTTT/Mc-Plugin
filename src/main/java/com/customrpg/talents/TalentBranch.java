package com.customrpg.talents;

/** The seventeen series. What each of them does is written in config/talents/&lt;name&gt;.yml and talents/series/&lt;name&gt;. */
public enum TalentBranch {
    FIRE("烈焰系"), DARK("暗黑系"), WEAPON("武器系"), TECH("科技系"), NATURE("自然系"), SUKUNA("宿儺系"), BLOOD("赤血操術系"), ASSASSIN("刺客系"), BEAST("野獸系"),
    BOW("風獵者之道"), FROST("冰霜系"), STORM("雷霆系"), EARTH("大地守衛系"), LIGHT("聖光系"), HUNTER("獵人・念能力"), NECROMANCER("死靈法師系"), CHICKEN("養雞大師");

    private final String displayName;
    TalentBranch(String displayName) { this.displayName = displayName; }
    public String getDisplayName() { return displayName; }
}
