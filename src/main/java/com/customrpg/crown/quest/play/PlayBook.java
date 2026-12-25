package com.customrpg.crown.quest.play;

import com.customrpg.crown.CrownData;
import com.customrpg.crown.CrownData.*;
import com.customrpg.utils.Explain;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.*;
import java.util.function.Predicate;

/**
 * Reads crown/plays.yml. A broken entry is named in {@link #problems()} and left out; that step of the main quest is then
 * done the plain way, by slaying as many as the map says.
 */
public final class PlayBook {
    private static final Levels TAME = new Levels(1, 1);
    private final Map<Integer, PlayPlan> steps = new TreeMap<>();
    private final List<String> problems = new ArrayList<>();

    /** @param monsters tells whether a kind of monster exists */
    public PlayBook(YamlConfiguration yaml, CrownData data, Predicate<String> monsters) {
        var all = yaml.getConfigurationSection("steps");
        if (all == null) { problems.add("plays.yml 少了 steps"); return; }
        for (String key : all.getKeys(false)) {
            try {
                Step step = key.matches("\\d{1,3}") ? data.step(Integer.parseInt(key)) : null;
                if (step == null) throw new IllegalArgumentException("主線沒有這一步");
                if (step.goal() != Goal.KILL && step.goal() != Goal.TALK) throw new IllegalArgumentException("只有打怪和說話的步驟可以換成玩法");
                var row = all.getConfigurationSection(key);
                if (row == null) throw new IllegalArgumentException("底下沒有內容");
                MobArea area = data.areas().get(step.area());
                PlayPlan plan = checked(PlayPlan.read(step.number(), row, area == null ? TAME : area.levels()), monsters);
                if (step.goal() == Goal.TALK) Explain.within("before", plan.before(), 1, step.dialogue().size());
                else if (plan.before() != 0) throw new IllegalArgumentException("before 只有說話的步驟才寫");
                steps.put(step.number(), plan);
            } catch (RuntimeException broken) { problems.add("plays.yml 的 steps." + key + "：" + Explain.why(broken) + "。這一步先照原本的方式過關"); }
        }
    }
    private static PlayPlan checked(PlayPlan plan, Predicate<String> monsters) {
        var kind = PlayKinds.ALL.get(plan.kind());
        if (kind == null) throw Explain.unknown("kind", plan.kind(), PlayKinds.ALL.keySet());
        var stages = plan.stages().stream().map(PlayPlan.Stage::id).toList();
        if (!stages.equals(kind.stages())) throw new IllegalArgumentException("stages 要照這個順序寫 " + String.join("、", kind.stages()));
        for (var group : plan.foes().values()) for (String id : group) if (!monsters.test(id)) throw new IllegalArgumentException("foes：沒有怪物「" + id + "」");
        return plan;
    }
    /** Null when this step has no scene of its own. */
    public PlayPlan of(int step) { return steps.get(step); }
    public Collection<PlayPlan> all() { return Collections.unmodifiableCollection(steps.values()); }
    public List<String> problems() { return Collections.unmodifiableList(problems); }
}
