import com.requiem.pet.PetState;

public final class PetStateTest {
    public static void main(String[] args) {
        long now = 1_700_000_000_000L;
        PetState state = new PetState(); state.lastTick = now;
        for (int i = 0; i < 20; i++) state.interact("feed", now);
        assert state.hunger == 100 && state.mood == 100;
        long count = state.interactions; state.interact("bogus", now); assert state.interactions == count;
        state.tick(now + 5000, false); assert state.action.equals("idle");
        state.energy = 40; state.interact("sleep", now + 5000);
        state.tick(now + 120000, false); assert state.energy == 46 && state.action.equals("sleep");
        state.interact("wake", now + 120000); assert state.action.equals("idle");

        PetState focus = new PetState(); focus.lastTick = now;
        focus.startFocus(25, now); long deadline = focus.focusDeadline;
        focus.startFocus(15, now + 1000); assert focus.focusDeadline == deadline;
        focus.pauseFocus(now + 120000); assert focus.focusSeconds == 120 && focus.focusRemaining == 23 * 60000;
        focus.tick(now + 600000, false); assert focus.focusRemaining == 23 * 60000;
        focus.resumeFocus(now + 600000); assert focus.remaining(now + 660000) == 22 * 60000;
        assert focus.tick(now + 600000 + 23 * 60000, false);
        assert focus.focusSeconds == 25 * 60 && focus.focusRemaining == 0;
        assert !focus.tick(now + 600000 + 24 * 60000, false);
        focus.startFocus(15, now + 2400000); focus.cancelFocus(now + 2460000);
        assert focus.focusSeconds == 26 * 60 && focus.focusDeadline == 0 && focus.focusRemaining == 0;
        PetState away = new PetState(); away.lastTick = now; away.tick(now + 864000000, false);
        assert away.hunger == 18 && away.companionSeconds == 0;
        System.out.println("Native PetState checks passed: clamping, action lifecycle, sleep recovery, timer completion/pause/cancel, bounded decay.");
    }
}
