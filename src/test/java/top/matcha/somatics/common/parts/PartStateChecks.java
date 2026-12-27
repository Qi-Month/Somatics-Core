package top.matcha.somatics.common.parts;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.parts.BodyPartDefinition;
import top.matcha.somatics.api.parts.BreakBehavior;
import top.matcha.somatics.api.parts.BreakStage;
import top.matcha.somatics.api.parts.PartPositioner;

/**
 * 部位运行期状态机的离线自检（不启动游戏, 不依赖 mixin 与网络）.
 */
public final class PartStateChecks {

    private PartStateChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        initialAndUnbreakable(c);
        multiStageBreak(c);
        severStopsPart(c);
        durabilityWrites(c);
        loadNormalization(c);
        resetRules(c);
        manualControls(c);
        return c.count();
    }

    private static BodyPartDefinition definition(String path, BreakStage... stages) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("somatics_core", "state_check/" + path);
        PartPositioner positioner = (host, partialTick) -> new AABB[0];
        return new BodyPartDefinition(id, Map.of(), List.of(stages), 1, positioner, Set.of());
    }

    private static void initialAndUnbreakable(CheckSupport c) {
        PartState unbreakable = new PartState(definition("unbreakable"));
        c.check(!unbreakable.canTakeStageDamage(), "empty stages cannot take stage damage");
        c.check(unbreakable.currentStage() == null, "empty stages have no current stage");
        c.equal(0, unbreakable.stageIndex(), "empty stages keep stageIndex 0");
        c.check(!unbreakable.broken() && !unbreakable.severed(), "empty stages are not broken/severed");
        c.equal(1.0F, unbreakable.durabilityPercent(), "unbreakable part shows full percent");
        c.equal(0.0F, unbreakable.currentStageMaxDurability(), "unbreakable part has no stage max");
        c.check(unbreakable.completeCurrentStage() == null, "unbreakable completeCurrentStage is null");
        unbreakable.setDurability(50.0F);
        c.equal(0.0F, unbreakable.durability(), "unbreakable durability remains zero");

        PartState normal = new PartState(definition("initial",
                new BreakStage(100.0F, BreakBehavior.BREAK), new BreakStage(50.0F, BreakBehavior.BREAK)));
        c.equal(0, normal.stageIndex(), "initial stage is 0");
        c.equal(2, normal.stageCount(), "stageCount reflects definition");
        c.equal(100.0F, normal.durability(), "initial durability equals first stage");
        c.equal(100.0F, normal.currentStageMaxDurability(), "initial stage max equals first stage");
        c.equal(1.0F, normal.durabilityPercent(), "initial percent is 1");
        c.check(normal.canTakeStageDamage(), "normal part can take stage damage");
        c.check(normal.currentStage() != null && normal.currentStage().durability() == 100.0F, "current stage resolves first");
    }

    private static void multiStageBreak(CheckSupport c) {
        BodyPartDefinition def = definition("multi",
                new BreakStage(100.0F, BreakBehavior.BREAK), new BreakStage(60.0F, BreakBehavior.BREAK));
        PartState state = new PartState(def);
        state.setDurability(30.0F);
        c.equal(0.3F, state.durabilityPercent(), "percent follows remaining durability");
        BreakStage first = state.completeCurrentStage();
        c.equal(def.stages().get(0), first, "completeCurrentStage returns completed stage");
        c.check(!state.broken() && !state.severed(), "non-final BREAK advances instead of fully breaking");
        c.equal(1, state.stageIndex(), "stageIndex advances to 1");
        c.equal(60.0F, state.durability(), "next stage durability resets to its full value");
        c.equal(60.0F, state.currentStageMaxDurability(), "stage max follows current stage");
        BreakStage second = state.completeCurrentStage();
        c.equal(def.stages().get(1), second, "final stage completion returns last stage");
        c.check(state.broken() && !state.severed(), "final BREAK fully breaks without severing");
        c.equal(2, state.stageIndex(), "fully broken stageIndex equals stageCount");
        c.equal(0.0F, state.durability(), "fully broken durability is zero");
        c.equal(0.0F, state.durabilityPercent(), "fully broken percent is zero");
        c.check(!state.canTakeStageDamage(), "fully broken cannot take more stage damage");
        c.check(state.currentStage() == null, "fully broken has no current stage");
        c.check(state.completeCurrentStage() == null, "fully broken completes nothing");
    }

    private static void severStopsPart(CheckSupport c) {
        BodyPartDefinition def = definition("sever",
                new BreakStage(80.0F, BreakBehavior.SEVER), new BreakStage(40.0F, BreakBehavior.BREAK));
        PartState state = new PartState(def);
        BreakStage completed = state.completeCurrentStage();
        c.check(completed != null && completed.behavior() == BreakBehavior.SEVER, "first stage is SEVER");
        c.check(state.broken() && state.severed(), "SEVER marks both broken and severed");
        c.equal(2, state.stageIndex(), "SEVER early still ends at stageCount");
        c.equal(0.0F, state.durability(), "severed durability is zero");
        c.check(!state.canTakeStageDamage(), "severed cannot take stage damage");
        c.check(state.currentStage() == null, "severed has no current stage");
    }

    private static void durabilityWrites(CheckSupport c) {
        PartState state = new PartState(definition("writes", new BreakStage(100.0F, BreakBehavior.BREAK)));
        state.setDurability(120.0F);
        c.equal(100.0F, state.durability(), "setter clamps above stage max");
        state.setDurability(-5.0F);
        c.equal(0.0F, state.durability(), "setter clamps below zero");
        state.setDurability(45.5F);
        c.equal(45.5F, state.durability(), "setter accepts in-range value");
        c.equal(0.455F, state.durabilityPercent(), "percent keeps precision");
        c.expectThrows(IllegalArgumentException.class, () -> state.setDurability(Float.NaN), "NaN durability rejected");
        c.expectThrows(IllegalArgumentException.class, () -> state.setDurability(Float.POSITIVE_INFINITY), "infinite durability rejected");
        state.completeCurrentStage();
        state.setDurability(10.0F);
        c.equal(0.0F, state.durability(), "broken setter is a no-op zero");
    }

    private static void loadNormalization(CheckSupport c) {
        BodyPartDefinition breakDef = definition("load_break",
                new BreakStage(100.0F, BreakBehavior.BREAK), new BreakStage(50.0F, BreakBehavior.BREAK));
        PartState state = new PartState(breakDef);
        state.load(1, 999.0F, true);
        c.equal(1, state.stageIndex(), "load keeps valid stage");
        c.equal(50.0F, state.durability(), "load clamps durability to stage max");
        c.check(!state.broken() && !state.severed(), "load ignores severed while not fully broken");
        state.load(2, 30.0F, true);
        c.check(state.broken() && !state.severed(), "load on BREAK-only definition rejects severed");
        c.equal(0.0F, state.durability(), "load fully broken resets durability");
        state.load(-4, Float.NaN, false);
        c.equal(0, state.stageIndex(), "load clamps negative stage to 0");
        c.equal(100.0F, state.durability(), "load NaN durability falls back to stage max");

        BodyPartDefinition severDef = definition("load_sever",
                new BreakStage(70.0F, BreakBehavior.BREAK), new BreakStage(30.0F, BreakBehavior.SEVER));
        PartState severState = new PartState(severDef);
        severState.load(7, 12.0F, true);
        c.equal(2, severState.stageIndex(), "load clamps high stage to stageCount");
        c.check(severState.broken() && severState.severed(), "load accepts severed when definition may sever");

        PartState unbreakable = new PartState(definition("load_unbreakable"));
        unbreakable.load(3, 20.0F, true);
        c.equal(0, unbreakable.stageIndex(), "unbreakable load keeps stage 0");
        c.equal(0.0F, unbreakable.durability(), "unbreakable load keeps durability 0");
        c.check(!unbreakable.broken() && !unbreakable.severed(), "unbreakable load ignores broken flags");
    }

    private static void resetRules(CheckSupport c) {
        BodyPartDefinition def = definition("reset",
                new BreakStage(40.0F, BreakBehavior.BREAK), new BreakStage(20.0F, BreakBehavior.SEVER));
        PartState state = new PartState(def);
        state.completeCurrentStage();
        state.completeCurrentStage();
        c.check(state.broken() && state.severed(), "reset fixture is fully severed");
        state.reset();
        c.equal(0, state.stageIndex(), "reset returns to stage 0");
        c.equal(40.0F, state.durability(), "reset restores first stage durability");
        c.check(!state.broken() && !state.severed(), "reset clears broken/severed");
        c.check(state.enabled() && state.pickable(), "reset restores enabled/pickable");
    }

    private static void manualControls(CheckSupport c) {
        BodyPartDefinition def = definition("manual",
                new BreakStage(40.0F, BreakBehavior.BREAK), new BreakStage(20.0F, BreakBehavior.SEVER));
        PartState state = new PartState(def);
        c.check(state.enabled() && state.pickable() && state.breakable(), "manual defaults all true");
        state.setBreakable(false);
        c.check(!state.breakable() && !state.canTakeStageDamage(), "breakable false blocks stage damage");
        state.setEnabled(false);
        c.check(!state.enabled() && !state.canTakeStageDamage(), "enabled false blocks stage damage");
        state.setEnabled(true);
        state.setBreakable(true);
        c.check(state.canTakeStageDamage(), "re-enabled breakable restores stage damage");
        state.setPickable(false);
        c.check(!state.pickable(), "pickable false recorded");
        c.check(state.canTakeStageDamage(), "pickable flag does not gate stage damage");
        state.setPickable(true);
        state.setDurability(12.5F);
        state.completeCurrentStage();
        c.equal(1, state.stageIndex(), "manual stage advance moves to stage 1");
        c.equal(20.0F, state.durability(), "manual stage advance refills new stage");
        state.setEnabled(false);
        state.setPickable(false);
        state.setBreakable(false);
        state.resetStage();
        c.equal(0, state.stageIndex(), "resetStage returns to stage 0");
        c.equal(40.0F, state.durability(), "resetStage refills first stage");
        c.check(!state.broken() && !state.severed(), "resetStage clears broken and severed");
        c.check(!state.enabled() && !state.pickable() && !state.breakable(), "resetStage keeps control flags");
        state.reset();
        c.check(state.enabled() && state.pickable() && state.breakable(), "reset restores control flags");
        state.completeCurrentStage();
        state.completeCurrentStage();
        c.check(state.broken() && state.severed(), "fixture fully severed");
        state.resetStage();
        c.check(!state.broken() && !state.severed(), "resetStage restores from sever");
        c.equal(40.0F, state.durability(), "resetStage from sever refills durability");
        state.applyControls(false, false, false);
        c.check(!state.enabled() && !state.pickable() && !state.breakable(), "applyControls writes all flags");
        state.load(0, 35.0F, false);
        c.check(state.enabled() && state.pickable() && state.breakable(), "load resets control flags to true");
        c.equal(35.0F, state.durability(), "load still restores durability");
        state.applyControls(true, false, false);
        c.check(state.enabled() && !state.pickable() && !state.breakable(), "applyControls after load keeps mix");
    }
}
